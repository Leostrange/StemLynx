package io.leostrange.uvr;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class DemucsModel {
    static final String NAME="htdemucs_fp16weights.onnx";
    static final long MIN_AVAILABLE_RAM=ModelRequirements.DEMUCS_MIN_AVAILABLE;
    static final long SIZE=165612636L;
    static final String SHA="d05c269d0178d2a72ad484b10b11dd370193fc923201c3b27a99f848745db70a";
    static final String SOURCE="https://huggingface.co/StemSplitio/htdemucs-onnx/resolve/d54ed9eb60e258ea82131c6ee14578628816456a/"+NAME;
    static final String MIRROR="https://github.com/Leostrange/StemLynx/releases/download/models-v1/"+NAME;
    static File file(Context c){return new File(new File(c.getFilesDir(),"demucs"),NAME);}
    static boolean installed(Context c){File f=file(c);return f.isFile()&&f.length()==SIZE;}
    static void verify(File f)throws Exception{
        if(f.length()!=SIZE||!SHA.equals(ModelCatalog.sha256(f)))throw new IOException("Контрольная сумма HTDemucs не совпадает");
    }
    static void download(Context c,AtomicBoolean stop,Separator.Progress progress)throws Exception{
        File dest=file(c),dir=dest.getParentFile();
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Не удалось создать каталог");
        File tmp=File.createTempFile("htdemucs-",".part",dir);
        try{
            if(!fetch(MIRROR,tmp,stop,progress,true))fetch(SOURCE,tmp,stop,progress,false);
            verify(tmp);AudioDecode.check(stop);
            if(!tmp.renameTo(dest))throw new IOException("Не удалось установить HTDemucs");
        }finally{tmp.delete();}
    }
    private static boolean fetch(String url,File tmp,AtomicBoolean stop,Separator.Progress progress,boolean fallback)throws Exception{
        HttpURLConnection conn=(HttpURLConnection)new URL(url).openConnection();
        conn.setConnectTimeout(20000);conn.setReadTimeout(30000);conn.setInstanceFollowRedirects(true);conn.setRequestProperty("Accept-Encoding","identity");
        try{
            int code=conn.getResponseCode();
            if(fallback&&(code==404||code==410))return false;
            if(code!=200||!"https".equalsIgnoreCase(conn.getURL().getProtocol()))throw new IOException("HTTP "+code);
            long count=0;int last=-1;
            try(InputStream in=new BufferedInputStream(conn.getInputStream());OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){
                byte[] b=new byte[65536];int n;
                while((n=in.read(b))!=-1){AudioDecode.check(stop);count+=n;if(count>SIZE)throw new IOException("Неверный размер модели");out.write(b,0,n);int p=(int)(100*count/SIZE);if(p!=last){last=p;progress.update(p,"HTDemucs · "+p+"%");}}
            }
            if(count!=SIZE)throw new IOException("Неполная загрузка HTDemucs");
            return true;
        }finally{conn.disconnect();}
    }
}
