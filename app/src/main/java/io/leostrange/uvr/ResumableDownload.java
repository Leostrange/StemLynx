package io.leostrange.uvr;

import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.*;

/** Downloads immutable, SHA-256-pinned files. Only a verified full file may be installed.
 * A short/interrupted body remains a prefix; invalid range headers never append. */
final class ResumableDownload {
    interface Open {HttpURLConnection open(String url)throws IOException;}
    interface Progress {void update(long bytes);}
    private static final Pattern RANGE=Pattern.compile("bytes ([0-9]+)-([0-9]+)/([0-9]+)");
    private static final class BadDigest extends IOException {BadDigest(){super("SHA-256 не совпадает; повреждённая загрузка удалена");}}
    static long partial(File f,long size){long n=f.isFile()?f.length():0;return n>=0&&n<=size?n:0;}
    static long remaining(File f,long size){return size-partial(f,size);}
    static void download(String mirror,String source,File f,long size,String sha,AtomicBoolean stop,Progress progress)throws Exception{
        download(mirror,source,f,size,sha,stop,progress,u->(HttpURLConnection)new URL(u).openConnection());
    }
    static void download(String mirror,String source,File f,long size,String sha,AtomicBoolean stop,Progress progress,Open open)throws Exception{
        if(size<=0||!sha.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid download identity");
        AudioDecode.check(stop);
        if(f.exists()&&f.length()>size)truncate(f,0);
        if(f.isFile()&&f.length()==size){
            if(sha.equals(ModelCatalog.sha256(f))){AudioDecode.check(stop);progress.update(size);return;}
            truncate(f,0);
        }
        // Limited automatic retries when the preceding response advanced the prefix.
        // On cancellation or network exhaustion the next user action resumes it.
        for(int attempt=0;attempt<3;attempt++){
            long before=partial(f,size);
            try{
                if(before==size){
                    if(!sha.equals(ModelCatalog.sha256(f))){if(!f.delete())truncate(f,0);throw new BadDigest();}
                    AudioDecode.check(stop);progress.update(size);return;
                }
                if(!fetch(mirror,f,size,stop,progress,true,open))fetch(source,f,size,stop,progress,false,open);
                AudioDecode.check(stop);
                if(f.length()!=size)throw new EOFException("Загрузка не завершена");
                if(!sha.equals(ModelCatalog.sha256(f))){
                    if(!f.delete())truncate(f,0);
                    throw new BadDigest();
                }
                AudioDecode.check(stop);progress.update(size);return;
            }catch(BadDigest e){throw e;}
            catch(IOException e){
                AudioDecode.check(stop);
                if(attempt==2||partial(f,size)<=before||e instanceof ProtocolException)throw e;
            }
        }
    }
    private static boolean fetch(String url,File f,long size,AtomicBoolean stop,Progress progress,boolean fallback,Open open)throws Exception{
        AudioDecode.check(stop);long offset=partial(f,size);
        if(f.getParentFile().getUsableSpace()<ModelRequirements.downloadSpace(size-offset))throw new IOException("Недостаточно места для оставшейся части");
        HttpURLConnection conn=open.open(url);conn.setConnectTimeout(20000);conn.setReadTimeout(15000);conn.setInstanceFollowRedirects(true);conn.setRequestProperty("Accept-Encoding","identity");
        if(offset>0)conn.setRequestProperty("Range","bytes="+offset+"-");
        try{
            int code=conn.getResponseCode();
            if(!"https".equalsIgnoreCase(conn.getURL().getProtocol()))throw new ProtocolException("Требуется HTTPS");
            if(fallback&&(code==404||code==410))return false;
            if(code!=200&&code!=206)throw new IOException("Ошибка загрузки HTTP "+code);
            String enc=conn.getHeaderField("Content-Encoding");
            if(enc!=null&&!enc.isEmpty()&&!"identity".equalsIgnoreCase(enc))throw new ProtocolException("Сжатый ответ не поддерживается");
            long start=0,end=size-1;
            if(code==206){
                Matcher m=RANGE.matcher(String.valueOf(conn.getHeaderField("Content-Range")));
                if(!m.matches())throw new ProtocolException("Неверный Content-Range");
                try{
                    start=Long.parseLong(m.group(1));end=Long.parseLong(m.group(2));long total=Long.parseLong(m.group(3));
                    if(start!=offset||end<start||end>=size||total!=size)throw new ProtocolException("Диапазон не совпадает с файлом");
                }catch(NumberFormatException e){throw new ProtocolException("Неверные числа Content-Range");}
            }
            long response=end-start+1,declared=conn.getContentLengthLong();
            if(declared>=0&&declared!=response)throw new ProtocolException("Размер HTTP-ответа не совпадает с диапазоном");
            if(code==200&&offset>0&&f.getParentFile().getUsableSpace()+offset<ModelRequirements.downloadSpace(size))throw new IOException("Сервер не поддерживает докачку; недостаточно места для полной загрузки");
            AudioDecode.check(stop);
            // A 200 reply to Range means restart; never append the full body.
            long count=start;progress.update(count);
            try(InputStream in=new BufferedInputStream(conn.getInputStream());OutputStream out=new BufferedOutputStream(new FileOutputStream(f,start>0))){
                byte[] b=new byte[65536];int n;
                while((n=in.read(b))!=-1){
                    AudioDecode.check(stop);
                    if(n>end+1-count)throw new ProtocolException("Ответ длиннее диапазона");
                    out.write(b,0,n);count+=n;progress.update(count);
                }
            }catch(ProtocolException e){truncate(f,start);throw e;}
            if(count!=end+1)throw new EOFException("Соединение прервано; часть сохранена");
            if(count!=size)throw new EOFException("Сервер вернул часть файла; продолжение сохранено");
            return true;
        }finally{conn.disconnect();}
    }
    private static void truncate(File f,long n)throws IOException{try(RandomAccessFile r=new RandomAccessFile(f,"rw")){r.setLength(n);}}
}
