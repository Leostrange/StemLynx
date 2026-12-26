package io.leostrange.uvr;

import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Fixed-length wave-input HTDemucs, streaming crossfades and bounded audio buffers. */
final class DemucsSeparator {
    static final int N=343980;
    static final String[] STEMS={"drums","bass","other","vocals"};
    static int overlap(Separator.Quality q){return q==Separator.Quality.FAST?N/8:q==Separator.Quality.HIGH?N/2:N/4;}
    static float blend(float previous,float current,int i,int overlap){
        float w=(i+1f)/(overlap+1f);return previous*(1-w)+current*w;
    }
    static void check(AtomicBoolean stop)throws IOException{if(stop.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Отменено");}
    static void run(File model,File pcm,long frames,File[] files,int threads,Separator.Quality quality,AtomicBoolean stop,Separator.Progress progress)throws Exception{
        if(frames<=0||pcm.length()!=frames*8L||files.length!=4)throw new IOException("Некорректный PCM");
        int overlap=overlap(quality),hop=N-overlap;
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
                if(!session.getInputNames().equals(Collections.singleton("mix"))||!session.getOutputNames().equals(Collections.singleton("stems")))throw new IOException("Несовместимая модель HTDemucs");
                TensorInfo in=(TensorInfo)session.getInputInfo().get("mix").getInfo();
                TensorInfo out=(TensorInfo)session.getOutputInfo().get("stems").getInfo();
                if(in.type!=OnnxJavaType.FLOAT||out.type!=OnnxJavaType.FLOAT||!Arrays.equals(in.getShape(),new long[]{1,2,N})||!Arrays.equals(out.getShape(),new long[]{1,4,2,N}))throw new IOException("Несовместимые тензоры HTDemucs");
                Wav[] wav={drums,bass,other,vocals};
                float[] mix=new float[2*N],left=new float[4],right=new float[4];
                float[][] tail=new float[4][2*overlap];
                byte[] bytes=new byte[N*8];boolean previous=false;long written=0;
                for(long start=-overlap;start<frames;start+=hop){
                    check(stop);Arrays.fill(mix,0);
                    long from=Math.max(0,start),end=Math.min(frames,start+N);
                    int count=(int)(end-from),offset=(int)(from-start);
                    source.seek(from*8);source.readFully(bytes,0,count*8);
                    ByteBuffer b=ByteBuffer.wrap(bytes,0,count*8).order(ByteOrder.LITTLE_ENDIAN);
                    for(int i=0;i<count;i++){mix[offset+i]=b.getFloat();mix[N+offset+i]=b.getFloat();}
                    progress.update(Math.min(99,1+(int)(98*written/frames)),"HTDemucs · анализ фрагмента…");
                    try(OnnxTensor tensor=OnnxTensor.createTensor(env,FloatBuffer.wrap(mix),new long[]{1,2,N});
                        OrtSession.Result result=session.run(Collections.singletonMap("mix",tensor))){
                        check(stop);
                        FloatBuffer data=((OnnxTensor)result.get(0)).getFloatBuffer();
                        if(data.remaining()!=8*N)throw new IOException("Некорректный размер результата");
                        for(int i=offset;i<Math.min(hop,N)&&start+i<frames;i++){
                            if((i&4095)==0)check(stop);
                            for(int s=0;s<4;s++){
                                float l=data.get(s*2*N+i),r=data.get((s*2+1)*N+i);
                                if(previous&&i<overlap){l=blend(tail[s][i],l,i,overlap);r=blend(tail[s][overlap+i],r,i,overlap);}
                                if(!Float.isFinite(l)||!Float.isFinite(r))throw new IOException("Некорректные значения HTDemucs");
                                left[s]=l;right[s]=r;
                            }
                            for(int s=0;s<4;s++)wav[s].add(left[s],right[s]);
                            written++;
                        }
                        for(int s=0;s<4;s++)for(int i=0;i<overlap;i++){
                            tail[s][i]=data.get(s*2*N+hop+i);tail[s][overlap+i]=data.get((s*2+1)*N+hop+i);
                        }
                    }
                    previous=true;
                }
                if(written!=frames)throw new IOException("Неполная запись HTDemucs");
            }
        }
        progress.update(100,"Готово");
    }
}
