package io.leostrange.uvr;

import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** CPU-only probe for a trusted, self-contained graph. Single finite-output trial. */
final class CustomModelProbe {
    static CustomMdx.Shape check(File model,AtomicBoolean stop)throws Exception{
        if(!model.isFile()||model.length()<=0||model.length()>CustomMdx.MAX_BYTES)throw new IOException("Пользовательская модель должна быть не больше 256 МиБ");
        AudioDecode.check(stop);
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        try(OrtSession.SessionOptions opts=new OrtSession.SessionOptions()){
            opts.setIntraOpNumThreads(1);opts.setInterOpNumThreads(1);
            opts.setMemoryPatternOptimization(false);opts.setCPUArenaAllocator(false);
            try(OrtSession session=env.createSession(model.getAbsolutePath(),opts)){
                AudioDecode.check(stop);
                if(session.getInputNames().size()!=1||session.getOutputNames().size()!=1)throw new IOException("Нужен один вход и один выход MDX-Net");
                String in=session.getInputNames().iterator().next(),out=session.getOutputNames().iterator().next();
                ValueInfo iv=session.getInputInfo().get(in).getInfo(),ov=session.getOutputInfo().get(out).getInfo();
                if(!(iv instanceof TensorInfo)||!(ov instanceof TensorInfo))throw new IOException("Вход и выход должны быть тензорами");
                TensorInfo i=(TensorInfo)iv,o=(TensorInfo)ov;
                CustomMdx.Shape shape=CustomMdx.shape(i.getShape(),o.getShape(),i.type==OnnxJavaType.FLOAT&&o.type==OnnxJavaType.FLOAT);
                long[] dims={1,4,shape.freq,shape.frames};
                FloatBuffer input=Separator.direct(shape.values()),output=Separator.direct(shape.values());
                // Finite deterministic nonzero test values also detect several classes of invalid graph.
                for(int n=0;n<input.capacity();n++)input.put(n,(n%17-8)*.001f);
                for(int n=0;n<output.capacity();n++)output.put(n,Float.NaN);
                AudioDecode.check(stop);
                try(OnnxTensor a=OnnxTensor.createTensor(env,input,dims);OnnxTensor b=OnnxTensor.createTensor(env,output,dims);
                    OrtSession.RunOptions run=new OrtSession.RunOptions();InferenceCancellation cancel=new InferenceCancellation(run,stop);
                    OrtSession.Result ignored=session.run(Collections.singletonMap(in,a),Collections.emptySet(),Collections.singletonMap(out,b),run)){
                    AudioDecode.check(stop);
                    for(int n=0;n<output.capacity();n++){
                        if((n&65535)==0)AudioDecode.check(stop);
                        if(!Float.isFinite(output.get(n)))throw new IOException("Пробный запуск вернул NaN/Inf");
                    }
                }
                return shape;
            }
        }
    }
}
