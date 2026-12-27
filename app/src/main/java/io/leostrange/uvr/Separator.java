package io.leostrange.uvr;
import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class Separator {
    interface Progress {void update(int percent,String label);}
    interface FragmentMetrics {
        void start();
        void end(long index,long count,long[] phases);
        default boolean etaUsable(){return true;}
    }
    private static long millisSince(long start){return (System.nanoTime()-start)/1000000L;}
    private static String eta(ProcessingTiming.Eta estimator,long done,long total){
        if(done>=total)return "";
        long seconds=estimator.remainingSeconds(total-done);
        if(seconds<0)return " · оценка после 2 стабильных фрагментов";
        return " · ~"+(seconds/60)+":"+String.format(Locale.ROOT,"%02d",seconds%60)+" без пауз";
    }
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
        run(model,cfg,pcm,length,primary,residual,threads,quality,cleanup,xnnpack,stop,progress,null);
    }
    static void run(File model,ModelConfig cfg,File pcm,long length,File primary,File residual,int threads,Quality quality,ResidualCleanup.Mode cleanup,boolean xnnpack,AtomicBoolean stop,Progress progress,FragmentMetrics metrics)throws Exception{
        try(Wav a=new Wav(primary);Wav b=new Wav(residual)){
            runToSink(model,cfg,pcm,length,threads,quality,cleanup,xnnpack,stop,progress,(l,r,ml,mr)->{a.add(l,r);b.add(ml-l,mr-r);},new MdxWorkspace(MdxWorkspace.values(cfg),quality.denoise),metrics);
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
        runToSink(model,cfg,pcm,length,threads,quality,requested,xnnpack,stop,progress,sink,new MdxWorkspace(MdxWorkspace.values(cfg),quality.denoise));
    }
    static void runToSink(File model,ModelConfig cfg,File pcm,long length,int threads,Quality quality,ResidualCleanup.Mode requested,boolean xnnpack,AtomicBoolean stop,Progress progress,Sink sink,MdxWorkspace workspace)throws Exception{
        runToSink(model,cfg,pcm,length,threads,quality,requested,xnnpack,stop,progress,sink,workspace,null);
    }
    private static void runToSink(File model,ModelConfig cfg,File pcm,long length,int threads,Quality quality,ResidualCleanup.Mode requested,boolean xnnpack,AtomicBoolean stop,Progress progress,Sink sink,MdxWorkspace workspace,FragmentMetrics metrics)throws Exception{
        if(length<=0||pcm.length()!=length*8L)throw new IOException("Некорректная длина PCM");
        ResidualCleanup.Mode cleanup=ResidualCleanup.effective(requested,cfg.stem);
        boolean vocals="Vocals".equalsIgnoreCase(cfg.stem);
        Spectral dsp=new Spectral(cfg.fft,cfg.freq,cfg.frames);
        int chunk=dsp.chunk,step=quality.step(chunk);
        MdxWindows windows=new MdxWindows(chunk,step,length);
        int values=MdxWorkspace.values(cfg);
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
                float[][] mix=new float[2][chunk],stem=new float[2][chunk];
                float[][] correction=cleanup==ResidualCleanup.Mode.OFF?null:new float[2][chunk];
                MdxOverlap overlap=new MdxOverlap(chunk,step);
                MdxPcmReader reader=new MdxPcmReader();
                FloatBuffer spectrum=workspace.input(values),prediction=workspace.output(values);
                float[] first=quality.denoise?workspace.first(values):null;
                if(quality.denoise&&first==null)throw new IOException("Несовместимый буфер фазового анализа");
                long written=0;
                ProcessingTiming.Eta estimator=new ProcessingTiming.Eta();
                try(OnnxTensor input=OnnxTensor.createTensor(env,spectrum,shape);
                    OnnxTensor output=OnnxTensor.createTensor(env,prediction,shape);
                    OrtSession.RunOptions runOptions=new OrtSession.RunOptions();
                    InferenceCancellation cancel=new InferenceCancellation(runOptions,stop)){
                    Map<String,OnnxTensor> inputs=Collections.singletonMap(inputName,input);
                    Map<String,OnnxTensor> outputs=Collections.singletonMap(outputName,output);
                    for(long index=0;index<windows.count;index++){
                        AudioDecode.check(stop);
                        long fragmentStarted=System.nanoTime();
                        if(metrics!=null)metrics.start();
                        // read, STFT, infer1, infer2, iSTFT, cleanup prep, STFT, infer1, infer2, iSTFT+apply, write
                        long[] phase=metrics==null?null:new long[11];
                        long phaseStart=System.nanoTime();
                        long start=windows.start(index);
                        long from=Math.max(start,0),to=Math.min(start+chunk,length);
                        reader.read(source,from,(int)(to-from),(int)(from-start),mix,stop);
                        if(phase!=null)phase[0]=millisSince(phaseStart);
                        phaseStart=System.nanoTime();dsp.forward(mix,true,spectrum);
                        if(phase!=null)phase[1]=millisSince(phaseStart);
                        AudioDecode.check(stop);
                        progress.update(10+(int)(89*index/windows.count),"MDX-Net · фрагмент "+(index+1)+" / "+windows.count+eta(estimator,index,windows.count));
                        infer(session,inputs,outputs,runOptions,spectrum,prediction,first,stop,phase,2);
                        AudioDecode.check(stop);
                        phaseStart=System.nanoTime();dsp.inverse(prediction,stem);
                        if(phase!=null)phase[4]=millisSince(phaseStart);
                        phaseStart=System.nanoTime();
                        boolean clean=correction!=null&&ResidualCleanup.prepare(mix,stem,correction,(int)(from-start),(int)(to-start),cfg.compensation,vocals);
                        if(phase!=null)phase[5]=millisSince(phaseStart);
                        if(clean){
                            AudioDecode.check(stop);
                            progress.update(10+(int)(89*(index+.5)/windows.count),"Очистка инструментала · "+(index+1)+" / "+windows.count+eta(estimator,index,windows.count));
                            phaseStart=System.nanoTime();dsp.forward(correction,true,spectrum);
                            if(phase!=null)phase[6]=millisSince(phaseStart);
                            AudioDecode.check(stop);
                            infer(session,inputs,outputs,runOptions,spectrum,prediction,first,stop,phase,7);
                            AudioDecode.check(stop);
                            phaseStart=System.nanoTime();dsp.inverse(prediction,correction);
                            if(cleanup==ResidualCleanup.Mode.ADAPTIVE)ResidualCleanup.applyAdaptive(mix,stem,correction,(int)(from-start),(int)(to-start),cfg.compensation,vocals);
                            else ResidualCleanup.apply(stem,correction,cleanup.strength,vocals);
                            if(phase!=null)phase[9]=millisSince(phaseStart);
                        }
                        phaseStart=System.nanoTime();
                        for(int i=windows.from(index);i<windows.until(index);i++){
                            if((i&4095)==0)AudioDecode.check(stop);
                            float l=overlap.sample(stem,0,i)*cfg.compensation;
                            float r=overlap.sample(stem,1,i)*cfg.compensation;
                            if(!Float.isFinite(l)||!Float.isFinite(r))throw new IOException("Модель вернула NaN/Inf");
                            sink.add(l,r,mix[0][i],mix[1][i]);written++;
                        }
                        if(index+1<windows.count)overlap.advance(stem);
                        long done=index+1;
                        boolean usable=true;
                        if(phase!=null){phase[10]=millisSince(phaseStart);metrics.end(done,windows.count,phase);usable=metrics.etaUsable();}
                        estimator.record(millisSince(fragmentStarted),usable);
                        progress.update(Math.min(99,10+(int)(89*done/windows.count)),"Разделение · "+done+" / "+windows.count+eta(estimator,done,windows.count));
                    }
                    if(written!=length)throw new IOException("Неполная дорожка MDX");
                }
            }
        }
    }
    private static void infer(OrtSession session,Map<String,OnnxTensor> inputs,Map<String,OnnxTensor> outputs,OrtSession.RunOptions runOptions,
                              FloatBuffer spectrum,FloatBuffer prediction,float[] first,AtomicBoolean stop,long[] phase,int offset)throws Exception{
        long started=System.nanoTime();
        try(OrtSession.Result ignored=session.run(inputs,Collections.emptySet(),outputs,runOptions)){}
        if(phase!=null)phase[offset]=millisSince(started);
        if(first!=null){
            started=System.nanoTime();
            AudioDecode.check(stop);
            for(int i=0;i<prediction.capacity();i++){first[i]=prediction.get(i);spectrum.put(i,-spectrum.get(i));}
            try(OrtSession.Result ignored=session.run(inputs,Collections.emptySet(),outputs,runOptions)){}
            for(int i=0;i<prediction.capacity();i++)prediction.put(i,(first[i]-prediction.get(i))*.5f);
            if(phase!=null)phase[offset+1]=millisSince(started);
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

