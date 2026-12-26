package io.leostrange.uvr;

import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Fixed-length wave-input HTDemucs with reusable pinned buffers and streaming crossfades. */
final class DemucsSeparator {
    static final int N=343980;
    static final String[] STEMS={"drums","bass","other","vocals"};
    static int overlap(Separator.Quality q){return q==Separator.Quality.FAST?N/8:q==Separator.Quality.HIGH?N/2:N/4;}
    static float blend(float previous,float current,int i,int overlap){
        float w=(i+1f)/(overlap+1f);return previous*(1-w)+current*w;
    }
    static void check(AtomicBoolean stop)throws IOException{if(stop.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Отменено");}
    static FloatBuffer direct(int values){return ByteBuffer.allocateDirect(values*4).order(ByteOrder.nativeOrder()).asFloatBuffer();}
    /** RunOptions supports native termination; join watcher before releasing native handle. */
    private static final class Cancellation implements AutoCloseable{
        private final Thread watcher;private volatile boolean done;
        Cancellation(OrtSession.RunOptions opts,AtomicBoolean stop){
            Thread owner=Thread.currentThread();
            watcher=new Thread(()->{
                try{
                    while(!done){
                        if(stop.get()||owner.isInterrupted()){opts.setTerminate(true);return;}
                        Thread.sleep(100);
                    }
                }catch(InterruptedException ignored){}catch(OrtException ignored){}
            },"htdemucs-cancel");
            watcher.setDaemon(true);watcher.start();
        }
        public void close(){
            done=true;watcher.interrupt();boolean interrupted=false;
            while(watcher.isAlive())try{watcher.join();}catch(InterruptedException e){interrupted=true;}
            if(interrupted)Thread.currentThread().interrupt();
        }
    }
    static void run(File model,File pcm,long frames,File[] files,int threads,Separator.Quality quality,AtomicBoolean stop,Separator.Progress progress)throws Exception{
        if(frames<=0||pcm.length()!=frames*8L||files.length!=4)throw new IOException("Некорректный PCM");
        int overlap=overlap(quality),hop=N-overlap;
        DemucsWindows windows=new DemucsWindows(N,overlap,frames);
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        progress.update(1,"HTDemucs · загрузка модели…");
        try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(Math.max(1,Math.min(threads,4)));
            options.setInterOpNumThreads(1);
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);
            options.setCPUArenaAllocator(false);
            options.setMemoryPatternOptimization(false);
            try(OrtSession session=env.createSession(model.getAbsolutePath(),options);
                RandomAccessFile source=new RandomAccessFile(pcm,"r");
                Wav drums=new Wav(files[0]);Wav bass=new Wav(files[1]);Wav other=new Wav(files[2]);Wav vocals=new Wav(files[3])){
                check(stop);
                if(!session.getInputNames().equals(Collections.singleton("mix"))||!session.getOutputNames().equals(Collections.singleton("stems")))throw new IOException("Несовместимая модель HTDemucs");
                TensorInfo in=(TensorInfo)session.getInputInfo().get("mix").getInfo();
                TensorInfo out=(TensorInfo)session.getOutputInfo().get("stems").getInfo();
                if(in.type!=OnnxJavaType.FLOAT||out.type!=OnnxJavaType.FLOAT||!Arrays.equals(in.getShape(),new long[]{1,2,N})||!Arrays.equals(out.getShape(),new long[]{1,4,2,N}))throw new IOException("Несовместимые тензоры HTDemucs");
                Wav[] wav={drums,bass,other,vocals};
                FloatBuffer mix=direct(2*N),data=direct(8*N);
                float[] left=new float[4],right=new float[4];
                float[][] tail=new float[4][2*overlap];
                byte[] bytes=new byte[N*8];long written=0;long started=System.nanoTime();
                try(OnnxTensor input=OnnxTensor.createTensor(env,mix,new long[]{1,2,N});
                    OnnxTensor output=OnnxTensor.createTensor(env,data,new long[]{1,4,2,N});
                    OrtSession.RunOptions runOptions=new OrtSession.RunOptions();
                    Cancellation cancel=new Cancellation(runOptions,stop)){
                    Map<String,OnnxTensor> inputs=Collections.singletonMap("mix",input);
                    Map<String,OnnxTensor> outputs=Collections.singletonMap("stems",output);
                    for(long index=0;index<windows.count;index++){
                        check(stop);
                        long start=windows.start(index),from=Math.max(0,start),end=Math.min(frames,start+N);
                        int count=(int)(end-from),offset=(int)(from-start);
                        // Clear padding only; real samples overwrite the interior in both channels.
                        for(int i=0;i<offset;i++){mix.put(i,0);mix.put(N+i,0);}
                        for(int i=offset+count;i<N;i++){mix.put(i,0);mix.put(N+i,0);}
                        source.seek(from*8);source.readFully(bytes,0,count*8);
                        ByteBuffer b=ByteBuffer.wrap(bytes,0,count*8).order(ByteOrder.LITTLE_ENDIAN);
                        for(int i=0;i<count;i++){mix.put(offset+i,b.getFloat());mix.put(N+offset+i,b.getFloat());}
                        String eta="";
                        if(index>0){long seconds=Math.round((System.nanoTime()-started)/1e9/index*(windows.count-index));eta=" · ~"+(seconds/60)+":"+String.format(Locale.ROOT,"%02d",seconds%60);}
                        progress.update(windows.percent(index),"HTDemucs · фрагмент "+(index+1)+"/"+windows.count+eta);
                        try(OrtSession.Result ignored=session.run(inputs,Collections.emptySet(),outputs,runOptions)){
                            check(stop);
                            for(int i=windows.from(index);i<windows.until(index);i++){
                                if((i&4095)==0)check(stop);
                                for(int s=0;s<4;s++){
                                    float l=data.get(s*2*N+i),r=data.get((s*2+1)*N+i);
                                    if(index>0&&i<overlap){l=blend(tail[s][i],l,i,overlap);r=blend(tail[s][overlap+i],r,i,overlap);}
                                    if(!Float.isFinite(l)||!Float.isFinite(r))throw new IOException("Некорректные значения HTDemucs");
                                    left[s]=l;right[s]=r;
                                }
                                for(int s=0;s<4;s++)wav[s].add(left[s],right[s]);written++;
                            }
                            if(!windows.last(index))for(int s=0;s<4;s++)for(int i=0;i<overlap;i++){
                                tail[s][i]=data.get(s*2*N+hop+i);tail[s][overlap+i]=data.get((s*2+1)*N+hop+i);
                            }
                        }
                    }
                }
                if(written!=frames)throw new IOException("Неполная запись HTDemucs");
            }
        }
        progress.update(100,"Готово");
    }
}
