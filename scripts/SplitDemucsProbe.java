package io.leostrange.uvr;

import ai.onnxruntime.*;
import java.util.*;
import java.nio.*;
import java.io.*;

/** Research probe: one graph/session at a time; pass-through tensors kept, not copied. */
public class SplitDemucsProbe {
    static final class Buffer implements AutoCloseable{
        final ByteBuffer data;final OnnxTensor tensor;
        Buffer(OrtEnvironment env,TensorInfo type)throws Exception{
            long elements=1;for(long dim:type.getShape()){if(dim<0)throw new IOException("Dynamic output "+type);elements=Math.multiplyExact(elements,dim);}
            long bytes=Math.multiplyExact(elements,type.type.size);if(bytes<=0||bytes>Integer.MAX_VALUE)throw new IOException("Bad output size");
            data=ByteBuffer.allocateDirect((int)bytes).order(ByteOrder.nativeOrder());tensor=OnnxTensor.createTensor(env,data,type.getShape(),type.type);
        }
        public void close(){tensor.close();}
    }
    public static void main(String[] args)throws Exception{
        File dir=new File(args[0]);int threads=Integer.parseInt(args[1]);int n=DemucsSeparator.N;
        OrtEnvironment env=OrtEnvironment.getEnvironment();Map<String,Buffer> live=new HashMap<>();
        try{
            try(OrtSession.SessionOptions opts=options(threads);OrtSession initial=env.createSession(new File(dir,"part0.onnx").getAbsolutePath(),opts)){
                TensorInfo info=(TensorInfo)initial.getInputInfo().get("mix").getInfo();
                Buffer mix=new Buffer(env,info);FloatBuffer b=mix.data.asFloatBuffer();
                for(int i=0;i<n;i++){float v=(float)(.05*Math.sin(i*.15));b.put(i,v);b.put(n+i,v*.8f);}
                live.put("mix",mix);
            }
            for(int i=0;i<9;i++){
                Map<String,Buffer> next=new HashMap<>();
                try(OrtSession.SessionOptions opts=options(threads);OrtSession s=env.createSession(new File(dir,"part"+i+".onnx").getAbsolutePath(),opts)){
                    Map<String,OnnxTensor> in=new HashMap<>(),out=new HashMap<>();
                    for(String key:s.getInputNames()){Buffer b=live.get(key);if(b==null)throw new IOException("Missing tensor "+key);in.put(key,b.tensor);}
                    for(String key:s.getOutputNames()){
                        Buffer b=live.get(key);
                        if(b==null){b=new Buffer(env,(TensorInfo)s.getOutputInfo().get(key).getInfo());out.put(key,b.tensor);}
                        next.put(key,b);
                    }
                    try(OrtSession.RunOptions run=new OrtSession.RunOptions();OrtSession.Result ignored=s.run(in,Collections.emptySet(),out,run)){}
                    System.out.println("part "+i+" passed; outputs="+next.size());System.out.flush();
                }catch(Throwable failure){for(Buffer b:next.values())if(!live.containsValue(b))b.close();throw failure;}
                for(Buffer b:live.values())if(!next.containsValue(b))b.close();
                live=next;
            }
            Buffer finalOut=live.get("stems");if(finalOut==null)throw new IOException("Missing stems");
            FloatBuffer out=finalOut.data.asFloatBuffer();if(out.capacity()!=8*n)throw new IOException("Wrong output length");
            double energy=0;for(int i=0;i<out.capacity();i++){float v=out.get(i);if(!Float.isFinite(v))throw new IOException("Nonfinite");energy+=Math.abs(v);}
            if(energy<=0)throw new IOException("Zero energy");
            System.out.println("PASS "+threads+" energy="+energy);
            if(args.length>2)try(DataOutputStream file=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(args[2])))){for(int i=0;i<out.capacity();i++)file.writeFloat(out.get(i));}
        }finally{for(Buffer b:live.values())b.close();}
    }
    static OrtSession.SessionOptions options(int threads)throws OrtException{
        OrtSession.SessionOptions o=new OrtSession.SessionOptions();o.setIntraOpNumThreads(threads);o.setInterOpNumThreads(1);
        o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);o.setCPUArenaAllocator(false);o.setMemoryPatternOptimization(false);return o;
    }
}
