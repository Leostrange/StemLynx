package io.leostrange.uvr;

import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Run one fixed-shape graph at a time; retain only reusable crossing tensors, not sessions. */
final class SplitDemucsEngine implements AutoCloseable {
    interface Stage {void update(int stage);}
    private static final long BUFFER_LIMIT=512L*1024*1024;
    private static final class Buffer implements AutoCloseable{
        final ByteBuffer data;final OnnxTensor tensor;final long[] shape;final OnnxJavaType type;
        Buffer(OrtEnvironment env,long[] shape,OnnxJavaType type,int bytes)throws Exception{
            this.shape=shape.clone();this.type=type;
            data=ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());tensor=OnnxTensor.createTensor(env,data,shape,type);
        }
        public void close(){tensor.close();}
    }
    private final OrtEnvironment env=OrtEnvironment.getEnvironment();private final File dir;private final int threads;
    private final Map<String,Buffer> pool=new HashMap<>();
    private long bufferBytes;
    final FloatBuffer mix;
    SplitDemucsEngine(File dir,int threads)throws Exception{
        this.dir=dir;this.threads=Math.max(1,Math.min(threads,4));
        mix=buffer("mix",new long[]{1,2,DemucsSeparator.N},OnnxJavaType.FLOAT).data.asFloatBuffer();
    }
    private Buffer buffer(String name,long[] shape,OnnxJavaType type)throws Exception{
        Buffer old=pool.get(name);
        if(old!=null){if(type!=old.type||!Arrays.equals(shape,old.shape))throw new IOException("Несовместимая форма тензора Lite");return old;}
        long elements=1;for(long dim:shape){if(dim<0)throw new IOException("Динамический тензор Lite");elements=Math.multiplyExact(elements,dim);}
        long bytes=Math.multiplyExact(elements,type.size);
        if(bytes<=0||bytes>BUFFER_LIMIT-bufferBytes)throw new IOException("Слишком большие промежуточные тензоры");
        Buffer b=new Buffer(env,shape,type,(int)bytes);pool.put(name,b);bufferBytes+=bytes;return b;
    }
    FloatBuffer run(AtomicBoolean stop,Stage progress)throws Exception{
        Map<String,Buffer> live=Collections.singletonMap("mix",pool.get("mix"));
        try(OrtSession.RunOptions run=new OrtSession.RunOptions();InferenceCancellation cancel=new InferenceCancellation(run,stop)){
            for(int i=0;i<SplitDemucsModel.PARTS;i++){
                DemucsSeparator.check(stop);progress.update(i+1);
                Map<String,Buffer> next=new HashMap<>();
                try(OrtSession.SessionOptions opts=new OrtSession.SessionOptions()){
                    opts.setIntraOpNumThreads(threads);opts.setInterOpNumThreads(1);
                    opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);opts.setCPUArenaAllocator(false);opts.setMemoryPatternOptimization(false);
                    try(OrtSession s=env.createSession(SplitDemucsModel.part(dir,i).getAbsolutePath(),opts)){
                        Map<String,OnnxTensor> in=new HashMap<>(),out=new HashMap<>();
                        for(String key:s.getInputNames()){
                            Buffer b=live.get(key);if(b==null)throw new IOException("Пропущен вход Lite");
                            TensorInfo info=(TensorInfo)s.getInputInfo().get(key).getInfo();
                            if(info.type!=b.type||!Arrays.equals(info.getShape(),b.shape))throw new IOException("Несовместимый вход Lite");
                            in.put(key,b.tensor);
                        }
                        for(String key:s.getOutputNames()){
                            TensorInfo info=(TensorInfo)s.getOutputInfo().get(key).getInfo();
                            Buffer b=buffer(key,info.getShape(),info.type);
                            // A graph output of the same name as an input is a pass-through value.
                            if(!in.containsKey(key))out.put(key,b.tensor);next.put(key,b);
                        }
                        DemucsSeparator.check(stop);
                        try(OrtSession.Result ignored=s.run(in,Collections.emptySet(),out,run)){}
                    }
                }
                live=next;
            }
        }
        Buffer b=live.get("stems");if(b==null||b.type!=OnnxJavaType.FLOAT||!Arrays.equals(b.shape,new long[]{1,4,2,DemucsSeparator.N}))throw new IOException("Неверный выход Lite");
        DemucsSeparator.check(stop);return b.data.asFloatBuffer();
    }
    long buffers(){return bufferBytes;}
    @Override public void close(){for(Buffer b:pool.values())b.close();pool.clear();}
}
