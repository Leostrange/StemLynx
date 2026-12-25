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
        try(Wav a=new Wav(primary);Wav b=new Wav(residual)){
            runToSink(model,cfg,pcm,length,threads,quality,stop,progress,(l,r,ml,mr)->{a.add(l,r);b.add(ml-l,mr-r);});
        }
        progress.update(100,"Готово");
    }
    interface Sink {void add(float l,float r,float mixL,float mixR)throws IOException;}
    static void runToSink(File model,ModelConfig cfg,File pcm,long length,int threads,Quality quality,AtomicBoolean stop,Progress progress,Sink sink)throws Exception{
        if(length<=0||pcm.length()!=length*8L)throw new IOException("Некорректная длина PCM");
        Spectral dsp=new Spectral(cfg.fft,cfg.freq,cfg.frames);
        int chunk=dsp.chunk, step=quality.step(chunk), prefix=quality.prefix(chunk);
        long[] shape={1,4,cfg.freq,cfg.frames};
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(threads);
            options.setInterOpNumThreads(1);
            options.setMemoryPatternOptimization(false);
            options.setCPUArenaAllocator(false);
            progress.update(10,"Загрузка MDX-Net…");
            try(OrtSession session=env.createSession(model.getAbsolutePath(),options);
                RandomAccessFile source=new RandomAccessFile(pcm,"r")){
                if(session.getInputNames().size()!=1||session.getOutputNames().size()!=1)throw new IOException("Ожидается классическая модель MDX с одним входом и выходом");
                String inputName=session.getInputNames().iterator().next();
                checkShape(session.getInputInfo().get(inputName).getInfo(),shape);
                checkShape(session.getOutputInfo().values().iterator().next().getInfo(),shape);
                float[][] sum=new float[2][chunk];float[] weights=new float[chunk],window=new float[chunk];
                for(int i=0;i<chunk;i++)window[i]=(float)(.5-.5*Math.cos(2*Math.PI*i/(chunk-1)));
                byte[] bytes=new byte[chunk*8];float[][] mix=new float[2][chunk];
                long total=(length+prefix+step-1)/step;long done=0;
                for(long start=-prefix;start<length;start+=step){
                    AudioDecode.check(stop);
                    Arrays.fill(mix[0],0);Arrays.fill(mix[1],0);
                    long from=Math.max(start,0),to=Math.min(start+chunk,length);
                    if(to>from){
                        int count=(int)(to-from),offset=(int)(from-start);
                        source.seek(from*8);source.readFully(bytes,0,count*8);
                        ByteBuffer data=ByteBuffer.wrap(bytes,0,count*8).order(ByteOrder.LITTLE_ENDIAN);
                        for(int i=0;i<count;i++){mix[0][i+offset]=data.getFloat();mix[1][i+offset]=data.getFloat();}
                    }
                    float[] spectrum=dsp.forward(mix,true);
                    AudioDecode.check(stop);
                    float[] prediction=infer(env,session,inputName,shape,spectrum);
                    if(quality.denoise){
                        AudioDecode.check(stop);
                        for(int i=0;i<spectrum.length;i++)spectrum[i]=-spectrum[i];
                        float[] reverse=infer(env,session,inputName,shape,spectrum);
                        for(int i=0;i<prediction.length;i++)prediction[i]=(prediction[i]-reverse[i])*.5f;
                    }
                    AudioDecode.check(stop);
                    float[][] stem=dsp.inverse(prediction);
                    for(int i=0;i<chunk;i++){
                        float w=window[i];weights[i]+=w;
                        for(int c=0;c<2;c++)sum[c][i]+=stem[c][i]*w;
                    }
                    for(int i=0;i<step&&start+i<length;i++){
                        if(start+i<0)continue;
                        float l=sum[0][i]/Math.max(1e-8f,weights[i])*cfg.compensation;
                        float r=sum[1][i]/Math.max(1e-8f,weights[i])*cfg.compensation;
                        if(!Float.isFinite(l)||!Float.isFinite(r))throw new IOException("Модель вернула NaN/Inf");
                        sink.add(l,r,mix[0][i],mix[1][i]);
                    }
                    shift(sum[0],step);shift(sum[1],step);shift(weights,step);
                    done++;progress.update(Math.min(99,10+(int)(89*done/total)),"Разделение · "+done+" / "+total);
                }
            }
        }

    }
    static float[] infer(OrtEnvironment env,OrtSession session,String name,long[] shape,float[] spectrum)throws Exception{
        float[] prediction=new float[spectrum.length];
        try(OnnxTensor tensor=OnnxTensor.createTensor(env,FloatBuffer.wrap(spectrum),shape);
            OrtSession.Result result=session.run(Collections.singletonMap(name,tensor))){
            OnnxValue value=result.get(0);
            if(!(value instanceof OnnxTensor))throw new IOException("Неожиданный тип результата");
            FloatBuffer buf=((OnnxTensor)value).getFloatBuffer();
            if(buf.remaining()!=prediction.length)throw new IOException("Размер результата не соответствует MDX");
            buf.get(prediction);
        }
        return prediction;
    }
    static void shift(float[] a,int step){System.arraycopy(a,step,a,0,a.length-step);Arrays.fill(a,a.length-step,a.length,0);}
    static void checkShape(ValueInfo info,long[] expected)throws IOException{
        if(!(info instanceof TensorInfo))throw new IOException("Модель не является тензорной");
        TensorInfo t=(TensorInfo)info;long[] actual=t.getShape();
        if(t.type!=OnnxJavaType.FLOAT||actual.length!=expected.length)throw new IOException("Ожидается float32 [1,4,F,T]");
        for(int i=0;i<actual.length;i++) if(actual[i]>0&&actual[i]!=expected[i])throw new IOException("Форма модели "+Arrays.toString(actual)+" не совпадает с "+Arrays.toString(expected));
    }
}
