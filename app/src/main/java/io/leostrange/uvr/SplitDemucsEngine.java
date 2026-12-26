package io.leostrange.uvr;

import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** One session at a time; allocate by live tensor lifetime, reuse the same slots per window. */
final class SplitDemucsEngine implements AutoCloseable {
    interface Stage {void update(int stage);}
    private static final long BUFFER_LIMIT=512L*1024*1024;
    private static final class Buffer implements AutoCloseable{
        final TensorArena.Lease lease;final OnnxTensor tensor;final long[] shape;final OnnxJavaType type;
        Buffer(OrtEnvironment env,TensorArena.Lease lease,long[] shape,OnnxJavaType type)throws Exception{
            this.lease=lease;this.shape=shape.clone();this.type=type;
            try{tensor=OnnxTensor.createTensor(env,lease.data,shape,type);}catch(Exception|Error e){lease.close();throw e;}
        }
        public void close(){try{tensor.close();}finally{lease.close();}}
    }
    private final OrtEnvironment env=OrtEnvironment.getEnvironment();private final File dir;private final int threads;
    private final TensorArena arena=new TensorArena(BUFFER_LIMIT);private final Set<Buffer> active=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Buffer mixBuffer;private Buffer lastOutput;
    final FloatBuffer mix;
    SplitDemucsEngine(File dir,int threads)throws Exception{
        this.dir=dir;this.threads=Math.max(1,Math.min(threads,4));
        mixBuffer=buffer("persistent:mix",new long[]{1,2,DemucsSeparator.N},OnnxJavaType.FLOAT);
        mix=mixBuffer.lease.data.asFloatBuffer();
    }
    private Buffer buffer(String key,long[] shape,OnnxJavaType type)throws Exception{
        long elements=1;for(long dim:shape){if(dim<=0)throw new IOException("Динамический тензор Lite");elements=Math.multiplyExact(elements,dim);}
        long bytes=Math.multiplyExact(elements,type.size);
        if(bytes<=0||bytes>BUFFER_LIMIT)throw new IOException("Слишком большие промежуточные тензоры");
        Buffer b=new Buffer(env,arena.acquire(key,(int)bytes),shape,type);active.add(b);return b;
    }
    private void release(Buffer b){if(b!=mixBuffer&&active.remove(b))b.close();}
    private static void validate(Buffer b,TensorInfo info)throws IOException{
        if(info.type!=b.type||!Arrays.equals(info.getShape(),b.shape))throw new IOException("Несовместимая форма тензора Lite");
    }
    FloatBuffer run(AtomicBoolean stop,Stage progress)throws Exception{
        if(lastOutput!=null){release(lastOutput);lastOutput=null;}
        Map<String,Buffer> live=Collections.singletonMap("mix",mixBuffer);
        try(OrtSession.RunOptions run=new OrtSession.RunOptions();InferenceCancellation cancel=new InferenceCancellation(run,stop)){
            for(int i=0;i<SplitDemucsModel.PARTS;i++){
                DemucsSeparator.check(stop);progress.update(i+1);
                Map<String,Buffer> next=new HashMap<>();
                try(OrtSession.SessionOptions opts=new OrtSession.SessionOptions()){
                    opts.setIntraOpNumThreads(threads);opts.setInterOpNumThreads(1);
                    opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);opts.setCPUArenaAllocator(false);opts.setMemoryPatternOptimization(false);
                    opts.addConfigEntry("session.intra_op.allow_spinning","0");
                    try(OrtSession s=env.createSession(SplitDemucsModel.part(dir,i).getAbsolutePath(),opts)){
                        Map<String,OnnxTensor> in=new HashMap<>(),out=new HashMap<>();
                        for(String key:s.getInputNames()){
                            Buffer b=live.get(key);if(b==null)throw new IOException("Пропущен вход Lite");
                            validate(b,(TensorInfo)s.getInputInfo().get(key).getInfo());in.put(key,b.tensor);
                        }
                        // Stable allocation order; each stage lives simultaneously with all its inputs.
                        List<String> keys=new ArrayList<>(s.getOutputNames());Collections.sort(keys);
                        for(String key:keys){
                            TensorInfo info=(TensorInfo)s.getOutputInfo().get(key).getInfo();
                            Buffer b=in.containsKey(key)?live.get(key):null;
                            if(b!=null)validate(b,info);
                            else {b=buffer(i+":"+key,info.getShape(),info.type);out.put(key,b.tensor);}
                            next.put(key,b);
                        }
                        DemucsSeparator.check(stop);
                        try(OrtSession.Result ignored=s.run(in,Collections.emptySet(),out,run)){}
                    }
                }
                // Release tensor handles only after inference and session closure.
                for(Buffer b:live.values())if(!next.containsValue(b))release(b);
                live=next;
            }
        }
        Buffer b=live.get("stems");if(b==null||b.type!=OnnxJavaType.FLOAT||!Arrays.equals(b.shape,new long[]{1,4,2,DemucsSeparator.N}))throw new IOException("Неверный выход Lite");
        for(Buffer other:live.values())if(other!=b)release(other);
        lastOutput=b;DemucsSeparator.check(stop);return b.lease.data.asFloatBuffer();
    }
    long buffers(){return arena.allocated();}
    long peakLiveBuffers(){return arena.peakLive();}
    @Override public void close(){for(Buffer b:active)b.close();active.clear();arena.close();}
}
