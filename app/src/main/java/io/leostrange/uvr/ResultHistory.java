package io.leostrange.uvr;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Versioned on-disk metadata alongside each result. A directory is never a result without valid metadata and WAVs. */
final class ResultHistory {
    private static final int MAGIC=0x53544c31;
    static final String METADATA="result.meta";
    static boolean validId(String id){return id!=null&&id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");}
    static final class Entry {
        final String id,source;final String[] stems;final long frames,created;final boolean complete,reference;
        Entry(String id,String source,String[] stems,long frames,long created,boolean complete,boolean reference){this.id=id;this.source=source;this.stems=stems.clone();this.frames=frames;this.created=created;this.complete=complete;this.reference=reference;}
        long bytes(){return (stems.length+(reference?1:0))*(44+frames*4);}
        File[] files(File root){File[] out=new File[stems.length];for(int i=0;i<out.length;i++)out[i]=new File(new File(root,id),"stem"+i+".wav");return out;}
    }
    static boolean validFrames(long frames){return frames>0&&frames<=0xffffffd0L/4;}
    static boolean complete(File dir,int count,long frames){
        if(!validFrames(frames)||(count!=2&&count!=4))return false;
        for(int i=0;i<count;i++){File f=new File(dir,"stem"+i+".wav");if(!f.isFile()||f.length()!=44+frames*4)return false;}
        return true;
    }
    static void write(File dir,String source,String[] stems,long frames,long created)throws IOException{
        if(!validId(dir.getName())||!complete(dir,stems.length,frames))throw new IOException("Неполный результат");
        if(source==null||source.isEmpty())source="audio";
        if(source.length()>4096)source=source.substring(0,4096);
        for(String stem:stems)if(stem==null||stem.isEmpty()||stem.length()>128||stem.contains("|"))throw new IOException("Некорректное имя дорожки");
        File temp=new File(dir,"result.meta.tmp"),target=new File(dir,METADATA);
        try{
            try(FileOutputStream file=new FileOutputStream(temp);DataOutputStream out=new DataOutputStream(file)){
                out.writeInt(MAGIC);out.writeLong(created);out.writeLong(frames);out.writeUTF(source);out.writeInt(stems.length);
                for(String stem:stems)out.writeUTF(stem);
                out.flush();file.getFD().sync();
            }
            Files.move(temp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{temp.delete();}
    }
    static Entry read(File dir){
        String id=dir.getName();if(!validId(id))return null;
        File metadata=new File(dir,METADATA);
        if(!metadata.isFile()||metadata.length()>32768)return null;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(metadata)))){
            if(in.readInt()!=MAGIC)return null;long created=in.readLong(),frames=in.readLong();String source=in.readUTF();int count=in.readInt();
            if(created<0||!validFrames(frames)||source.isEmpty()||source.length()>4096||(count!=2&&count!=4))return null;
            String[] stems=new String[count];for(int i=0;i<count;i++){stems[i]=in.readUTF();if(stems[i].isEmpty()||stems[i].length()>128||stems[i].contains("|"))return null;}
            if(in.read()!=-1)return null;
            return new Entry(id,source,stems,frames,created,complete(dir,count,frames),ReferenceWave.available(dir,frames)!=null);
        }catch(IOException|RuntimeException e){return null;}
    }
    static List<Entry> list(File root){
        List<Entry> result=new ArrayList<>();File[] dirs=root.listFiles();if(dirs!=null)for(File d:dirs)if(d.isDirectory()){Entry e=read(d);if(e!=null)result.add(e);}
        result.sort(Comparator.comparingLong((Entry e)->e.created).reversed().thenComparing(e->e.id));return result;
    }
    static long usedBytes(File root){
        long n=0;File[] dirs=root.listFiles();if(dirs!=null)for(File d:dirs)if(d.isDirectory()&&validId(d.getName())){
            File[] files=d.listFiles();if(files!=null)for(File f:files)if(f.isFile())n+=f.length();
        }return n;
    }
    static boolean delete(File dir){
        if(!validId(dir.getName())||!dir.isDirectory())return false;
        File[] files=dir.listFiles();if(files==null)return false;
        // Never recurse into unexpected directory paths; retain metadata until the other files are removed.
        for(File f:files)if(!METADATA.equals(f.getName())&&(!f.isFile()||!f.delete()))return false;
        File meta=new File(dir,METADATA);if(meta.exists()&&!meta.delete())return false;
        return dir.delete();
    }
}
