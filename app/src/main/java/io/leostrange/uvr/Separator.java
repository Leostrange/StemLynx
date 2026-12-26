package io.leostrange.uvr;
import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class Separator {
    interface Progress {void update(int percent,String label);}
    enum Quality {
        FAST(75,false), BALANCED(50,false), HIGH(50,true);
        final int stepPercent; final boolean denoise;
        Quality(int stepPercent,boolean denoise){this.stepPercent=stepPercent;this.denoise=denoise;}
        int step(int chunk){return chunk*stepPercent/100;}
        int prefix(int chunk){return chunk-step(chunk);}
    }
    static void run(File model,ModelConfig cfg,File pcm,long length,File primary,File residual,int threads,AtomicBoolean stop,Progress progress)throws Exception{
        run(model,cfg,pcm,length,primary,residual,threads,Quality.BALANCED,stop,progress);
    }
    static void run(File model,ModelConfig cfg,File pcm,long length,File primary,File residual,int threads,Quality quality,AtomicBoolean stop,Progress progress)throws Exception{
        run(model,cfg,pcm,length,primary,residual,threads,quality,ResidualCleanup.Mode.OFF,stop,progress);
    }
    static void run(File model,ModelConfig cfg,File pcm,long length,File primary,File residual,int threads,Quality quality,ResidualCleanup.Mode cleanup,AtomicBoolean stop,Progress progress)throws Exception{
        run(model,cfg,pcm,length,primary,residual,threads,quality,cleanup,false,stop,progress);
    }
    static void run(File model,ModelConfig cfg,File pcm,long length,File primary,File residual,int threads,Quality quality,ResidualCleanup.Mode cleanup,boolean xnnpack,AtomicBoolean stop,Progress progress)throws Exception{
        try(Wav a=new Wav(primary);Wav b=new Wav(residual)){
            runToSink(model,cfg,pcm,length,threads,quality,cleanup,xnnpack,stop,progress,(l,r,ml,mr)->{a.add(l,r);b.add(ml-l,mr-r);});
        }
        progress.update(100,"Готово");
    }
    interface Sink {void add(float l,float r,float mixL,float mixR)throws IOException;}
    static void runToSink(File model,ModelConfig cfg,File pcm,long length,int threads,Quality quality,AtomicBoolean stop,Progress progress,Sink sink)throws Exception{
        runToSink(model,cfg,pcm,length,threads,quality,ResidualCleanup.Mode.OFF,stop,progress,sink);
    }
    static void runToSink(File model,ModelConfig cfg,File pcm,long length,int threads,Quality quality,ResidualCleanup.Mode requested,AtomicBoolean stop,Progress progress,Sink sink)throws Exception{
        runToSink(model,cfg,pcm,length,threads,quality,requested,false,stop,progress,sink);
    }
    static void runToSink(File model,ModelConfig cfg,File pcm,long length,int threads,Quality quality,ResidualCleanup.Mode requested,boolean xnnpack,AtomicBoolean stop,Progress progress,Sink sink)throws Exception{
        if(length<=0||pcm.length()!=length*8L)throw new IOException("Некорректная длина PCM");
        ResidualCleanup.Mode cleanup=ResidualCleanup.effective(requested,cfg.stem);
        boolean vocals="Vocals".equalsIgnoreCase(cfg.stem);
        Spectral dsp=new Spectral(cfg.fft,cfg.freq,cfg.frames);
        int chunk=dsp.chunk,step=quality.step(chunk);
        MdxWindows windows=new MdxWindows(chunk,step,length);
        int values=4*cfg.freq*cfg.frames;
        long[] shape={1,4,cfg.freq,cfg.frames};
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(xnnpack?1:threads);
            options.setInterOpNumThreads(1);
            if(xnnpack){
                options.addConfigEntry("session.intra_op.allow_spinning","0");
                options.addXnnpack(Collections.singletonMap("intra_op_num_threads",Integer.toString(threads)));
            }
            options.setMemoryPatternOptimization(false);
            options.setCPUArenaAllocator(false);
            progress.update(10,"Загрузка MDX-Net…");
            try(OrtSession session=env.createSession(model.getAbsolutePath(),options);
                RandomAccessFile source=new RandomAccessFile(pcm,"r")){
                if(session.getInputNames().size()!=1||session.getOutputNames().size()!=1)throw new IOException("Ожидается классическая модель MDX с одним входом и выходом");
                String inputName=session.getInputNames().iterator().next(),outputName=session.getOutputNames().iterator().next();
                checkShape(session.getInputInfo().get(inputName).getInfo(),shape);
                checkShape(session.getOutputInfo().get(outputName).getInfo(),shape);
                float[][] sum=new float[2][chunk],mix=new float[2][chunk],stem=new float[2][chunk];
                float[][] correction=cleanup==ResidualCleanup.Mode.OFF?null:new float[2][chunk];
                float[] weights=new float[chunk],window=new float[chunk];
                for(int i=0;i<chunk;i++)window[i]=MdxWindows.weight(i,chunk);
                byte[] bytes=new byte[chunk*8];
                FloatBuffer spectrum=direct(values),prediction=direct(values);
                float[] first=quality.denoise?new float[values]:null;
                long written=0,started=System.nanoTime();
                try(OnnxTensor input=OnnxTensor.createTensor(env,spectrum,shape);
                    OnnxTensor output=OnnxTensor.createTensor(env,prediction,shape);
                    OrtSession.RunOptions runOptions=new OrtSession.RunOptions();
                    InferenceCancellation cancel=new InferenceCancellation(runOptions,stop)){
                    Map<String,OnnxTensor> inputs=Collections.singletonMap(inputName,input);
                    Map<String,OnnxTensor> outputs=Collections.singletonMap(outputName,output);
                    for(long index=0;index<windows.count;index++){
                        AudioDecode.check(stop);
                        long start=windows.start(index);
                        Arrays.fill(mix[0],0);Arrays.fill(mix[1],0);
                        long from=Math.max(start,0),to=Math.min(start+chunk,length);
                        if(to>from){
                            int count=(int)(to-from),offset=(int)(from-start);
                            source.seek(from*8);source.readFully(bytes,0,count*8);
                            ByteBuffer data=ByteBuffer.wrap(bytes,0,count*8).order(ByteOrder.LITTLE_ENDIAN);
                            for(int i=0;i<count;i++){mix[0][i+offset]=data.getFloat();mix[1][i+offset]=data.getFloat();}
                        }
                        dsp.forward(mix,true,spectrum);
                        AudioDecode.check(stop);
                        progress.update(10+(int)(89*index/windows.count),"MDX-Net · фрагмент "+(index+1)+" / "+windows.count);
                        infer(session,inputs,outputs,runOptions,spectrum,prediction,first,stop);
                        AudioDecode.check(stop);
                        dsp.inverse(prediction,stem);
                        if(correction!=null&&ResidualCleanup.prepare(mix,stem,correction,(int)(from-start),(int)(to-start),cfg.compensation,vocals)){
                            AudioDecode.check(stop);
                            progress.update(10+(int)(89*(index+.5)/windows.count),"Очистка инструментала · "+(index+1)+" / "+windows.count);
                            dsp.forward(correction,true,spectrum);
                            AudioDecode.check(stop);
                            infer(session,inputs,outputs,runOptions,spectrum,prediction,first,stop);
                            AudioDecode.check(stop);
                            dsp.inverse(prediction,correction);
                            if(cleanup==ResidualCleanup.Mode.ADAPTIVE)ResidualCleanup.applyAdaptive(mix,stem,correction,(int)(from-start),(int)(to-start),cfg.compensation,vocals);
                            else ResidualCleanup.apply(stem,correction,cleanup.strength,vocals);
                        }
                        for(int i=0;i<chunk;i++){
                            float w=window[i];weights[i]+=w;
                            for(int c=0;c<2;c++)sum[c][i]+=stem[c][i]*w;
                        }
                        for(int i=windows.from(index);i<windows.until(index);i++){
                            if((i&4095)==0)AudioDecode.check(stop);
                            float l=sum[0][i]/Math.max(1e-8f,weights[i])*cfg.compensation;
                            float r=sum[1][i]/Math.max(1e-8f,weights[i])*cfg.compensation;
                            if(!Float.isFinite(l)||!Float.isFinite(r))throw new IOException("Модель вернула NaN/Inf");
                            sink.add(l,r,mix[0][i],mix[1][i]);written++;
                        }
                        shift(sum[0],step);shift(sum[1],step);shift(weights,step);
                        long done=index+1;
                        long seconds=Math.round((System.nanoTime()-started)/1e9/done*(windows.count-done));
                        progress.update(Math.min(99,10+(int)(89*done/windows.count)),"Разделение · "+done+" / "+windows.count+(seconds>0?" · ~"+(seconds/60)+":"+String.format(Locale.ROOT,"%02d",seconds%60):""));
                    }
                    if(written!=length)throw new IOException("Неполная дорожка MDX");
                }
            }
        }
    }
    private static void infer(OrtSession session,Map<String,OnnxTensor> inputs,Map<String,OnnxTensor> outputs,OrtSession.RunOptions runOptions,
                              FloatBuffer spectrum,FloatBuffer prediction,float[] first,AtomicBoolean stop)throws Exception{
        try(OrtSession.Result ignored=session.run(inputs,Collections.emptySet(),outputs,runOptions)){}
        if(first!=null){
            AudioDecode.check(stop);
            for(int i=0;i<first.length;i++){first[i]=prediction.get(i);spectrum.put(i,-spectrum.get(i));}
            try(OrtSession.Result ignored=session.run(inputs,Collections.emptySet(),outputs,runOptions)){}
            for(int i=0;i<first.length;i++)prediction.put(i,(first[i]-prediction.get(i))*.5f);
        }
    }
    static FloatBuffer direct(int values){return ByteBuffer.allocateDirect(values*4).order(ByteOrder.nativeOrder()).asFloatBuffer();}
    static void shift(float[] a,int step){System.arraycopy(a,step,a,0,a.length-step);Arrays.fill(a,a.length-step,a.length,0);}
    static void checkShape(ValueInfo info,long[] expected)throws IOException{
        if(!(info instanceof TensorInfo))throw new IOException("Модель не является тензорной");
        TensorInfo t=(TensorInfo)info;long[] actual=t.getShape();
        if(t.type!=OnnxJavaType.FLOAT||actual.length!=expected.length)throw new IOException("Ожидается float32 [1,4,F,T]");
        for(int i=0;i<actual.length;i++) if(actual[i]>0&&actual[i]!=expected[i])throw new IOException("Форма модели "+Arrays.toString(actual)+" не совпадает с "+Arrays.toString(expected));
    }
}
