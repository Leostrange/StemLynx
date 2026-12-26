package io.leostrange.uvr;
import ai.onnxruntime.*;
import java.util.*;
import java.nio.*;
import java.io.*;

/** Single-window memory probe; external process RSS measurement required. */
public class DemucsMemoryProfile {
    public static void main(String[] args)throws Exception{
        File model=new File(args[0]);int threads=Integer.parseInt(args[1]);
        if(!DemucsModel.SHA.equals(ModelCatalog.sha256(model)))throw new AssertionError("Wrong model");
        OrtEnvironment env=OrtEnvironment.getEnvironment();int n=DemucsSeparator.N;
        try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(threads);options.setInterOpNumThreads(1);
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.valueOf(args[2]));
            options.setCPUArenaAllocator(false);options.setMemoryPatternOptimization(false);
            try(OrtSession session=env.createSession(model.getAbsolutePath(),options)){
                System.out.println("input "+session.getInputInfo()+" output "+session.getOutputInfo());
                FloatBuffer mix=DemucsSeparator.direct(2*n),out=DemucsSeparator.direct(8*n);
                for(int i=0;i<n;i++){float v=(float)(.05*Math.sin(i*.15));mix.put(i,v);mix.put(n+i,v*.8f);}
                try(OnnxTensor a=OnnxTensor.createTensor(env,mix,new long[]{1,2,n});
                    OnnxTensor b=OnnxTensor.createTensor(env,out,new long[]{1,4,2,n});
                    OrtSession.RunOptions run=new OrtSession.RunOptions();
                    OrtSession.Result ignored=session.run(Collections.singletonMap("mix",a),Collections.emptySet(),Collections.singletonMap("stems",b),run)){
                    double energy=0;for(int i=0;i<8*n;i++){float v=out.get(i);if(!Float.isFinite(v))throw new AssertionError("Nonfinite");energy+=Math.abs(v);}
                    if(energy<=0)throw new AssertionError("Zero signal");
                    System.out.println("PASS "+threads+" "+args[2]+" energy="+energy);
                    if(args.length>3)try(DataOutputStream file=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(args[3])))){for(int i=0;i<out.capacity();i++)file.writeFloat(out.get(i));}
                }
            }
        }
    }
}
