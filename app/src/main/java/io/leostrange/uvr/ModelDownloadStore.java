package io.leostrange.uvr;

import android.content.Context;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/** Only catalog-download staging and identifiable old model staging files.
 * No general cache traversal; installed models, job/history and update files excluded. */
final class ModelDownloadStore {
    static final Object LOCK=new Object();
    static final long DAY=24*60*60*1000L;
    private static final Pattern PART=Pattern.compile("[a-f0-9]{64}\\.part");
    private static final Pattern OLD_CACHE=Pattern.compile("(?:model|import|custom-mdx)-[0-9]+\\.part");
    private static final Pattern OLD_DEMUCS=Pattern.compile("htdemucs-[0-9]+\\.part");
    private static final Pattern OLD_LITE=Pattern.compile("htdemucs-lite-[0-9]+\\.part");
    private static final Set<String> ACTIVE=java.util.concurrent.ConcurrentHashMap.newKeySet();
    static File folder(Context c){return new File(c.getFilesDir(),"model-downloads");}
    static File part(Context c,String hash){if(!hash.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid hash");return new File(folder(c),hash+".part");}
    static File ensure(Context c,String hash)throws IOException{File d=folder(c);if(!d.isDirectory()&&!d.mkdirs())throw new IOException("Не удалось создать каталог загрузок");return part(c,hash);}
    static long remaining(Context c,String hash,long total){return ResumableDownload.remaining(part(c,hash),total);}
    static File newImport(Context c)throws IOException{synchronized(LOCK){File f=File.createTempFile("custom-mdx-",".part",c.getCacheDir());ACTIVE.add(f.getAbsolutePath());return f;}}
    static void releaseImport(File f){if(f==null)return;f.delete();ACTIVE.remove(f.getAbsolutePath());}
    static List<File> eligible(File dir,Pattern pattern,long now,long minAge,Set<String> active){
        ArrayList<File> out=new ArrayList<>();File[] files=dir.listFiles();if(files==null)return out;
        for(File f:files)if(pattern.matcher(f.getName()).matches()&&Files.isRegularFile(f.toPath(),LinkOption.NOFOLLOW_LINKS)
            &&!active.contains(f.getAbsolutePath())&&(minAge==0||f.lastModified()>0&&now-f.lastModified()>=minAge))out.add(f);
        return out;
    }
    static List<File> partials(File dir){return eligible(dir,PART,0,0,Collections.emptySet());}
    static List<File> obsolete(File cache,File demucs,File lite,long now,Set<String> active){
        List<File> f=eligible(cache,OLD_CACHE,now,DAY,active);f.addAll(eligible(demucs,OLD_DEMUCS,now,DAY,active));f.addAll(eligible(lite,OLD_LITE,now,DAY,active));return f;
    }
    static long bytes(List<File> files){long sum=0;for(File f:files)sum+=f.length();return sum;}
    static long partialBytes(Context c){return bytes(partials(folder(c)));}
    static long obsoleteBytes(Context c){
        // Active imports are rare; a snapshot allows this read without waiting on networking.
        return bytes(obsolete(c.getCacheDir(),DemucsModel.file(c).getParentFile(),SplitDemucsModel.folder(c),System.currentTimeMillis(),ACTIVE));
    }
    static long clear(Context c,boolean partial)throws IOException{
        synchronized(LOCK){
            List<File> list=partial?partials(folder(c)):obsolete(c.getCacheDir(),DemucsModel.file(c).getParentFile(),SplitDemucsModel.folder(c),System.currentTimeMillis(),ACTIVE);
            long removed=0;boolean failed=false;for(File f:list){long bytes=f.length();if(f.delete())removed+=bytes;else failed=true;}
            if(failed)throw new IOException("Освобождено "+removed+" байт; некоторые файлы удалить не удалось");return removed;
        }
    }
}
