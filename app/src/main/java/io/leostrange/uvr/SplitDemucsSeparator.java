package io.leostrange.uvr;
import java.io.*;
import java.nio.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Stream one audio window through the nine parts; same overlap and file format as HTDemucs. */
final class SplitDemucsSeparator {
    static void run(File dir,File pcm,long frames,File[] files,int threads,Separator.Quality quality,AtomicBoolean stop,Separator.Progress progress)throws Exception{
        run(dir,pcm,frames,files,threads,quality,stop,progress,(allocated,peak)->{});
    }
    interface BufferStats {void update(long allocated,long peakLive);}
    static void run(File dir,File pcm,long frames,File[] files,int threads,Separator.Quality quality,AtomicBoolean stop,Separator.Progress progress,BufferStats stats)throws Exception{
        if(frames<=0||pcm.length()!=frames*8L||files.length!=4)throw new IOException("Некорректный PCM");
        int n=DemucsSeparator.N,overlap=DemucsSeparator.overlap(quality),hop=n-overlap;
        DemucsWindows windows=new DemucsWindows(n,overlap,frames);
        progress.update(1,"HTDemucs Lite · подготовка…");
        try(SplitDemucsEngine engine=new SplitDemucsEngine(dir,threads);RandomAccessFile source=new RandomAccessFile(pcm,"r");
            Wav drums=new Wav(files[0]);Wav bass=new Wav(files[1]);Wav other=new Wav(files[2]);Wav vocals=new Wav(files[3])){
            Wav[] wav={drums,bass,other,vocals};float[][] tail=new float[4][2*overlap];
            byte[] bytes=new byte[n*8];ByteBuffer input=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);long written=0;
            for(long index=0;index<windows.count;index++){
                DemucsSeparator.check(stop);long start=windows.start(index),from=Math.max(0,start),end=Math.min(frames,start+n);
                int count=(int)(end-from),offset=(int)(from-start);FloatBuffer mix=engine.mix;
                for(int i=0;i<offset;i++){mix.put(i,0);mix.put(n+i,0);}
                for(int i=offset+count;i<n;i++){mix.put(i,0);mix.put(n+i,0);}
                source.seek(from*8);source.readFully(bytes,0,count*8);input.clear();input.limit(count*8);
                for(int i=0;i<count;i++){mix.put(offset+i,input.getFloat());mix.put(n+offset+i,input.getFloat());}
                final long win=index;
                FloatBuffer data=engine.run(stop,stage->progress.update(1+(int)(98*(win+(stage-1)/9d)/windows.count),"HTDemucs Lite · фрагмент "+(win+1)+"/"+windows.count+" · этап "+stage+"/9"));
                if(index==0)stats.update(engine.buffers(),engine.peakLiveBuffers());
                for(int i=windows.from(index);i<windows.until(index);i++){
                    if((i&4095)==0)DemucsSeparator.check(stop);
                    for(int s=0;s<4;s++){
                        float l=data.get(s*2*n+i),r=data.get(s*2*n+n+i);
                        if(index>0&&i<overlap){l=DemucsSeparator.blend(tail[s][i],l,i,overlap);r=DemucsSeparator.blend(tail[s][overlap+i],r,i,overlap);}
                        if(!Float.isFinite(l)||!Float.isFinite(r))throw new IOException("Некорректные значения Lite");
                        wav[s].add(l,r);
                    }
                    written++;
                }
                if(!windows.last(index))for(int s=0;s<4;s++)for(int i=0;i<overlap;i++){
                    tail[s][i]=data.get(s*2*n+hop+i);tail[s][overlap+i]=data.get(s*2*n+n+hop+i);
                }
            }
            if(written!=frames)throw new IOException("Неполная запись HTDemucs Lite");
        }
        progress.update(100,"Готово");
    }
}
