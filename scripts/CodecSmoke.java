package io.leostrange.uvr;
import java.io.*;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
public class CodecSmoke{
    public static void main(String[] args)throws Exception{
        File dir=new File(args[0]);dir.mkdirs();int n=44100*15+37;File source=new File(dir,"source.wav");
        Random random=new Random(123);
        try(Wav w=new Wav(source)){
            for(int i=0;i<n;i++){
                float l,r;
                if(i<4096){l=r=0;}else if(i<8192){l=(short)random.nextInt()/32768f;r=(short)random.nextInt()/32768f;}
                else{l=(float)(.4*Math.sin(i*.15));r=(float)(.3*Math.sin(i*.21));}
                w.add(l,r);
            }
        }
        for(ExportFormat format:ExportFormat.values()){
            String name=format.name().toLowerCase(java.util.Locale.ROOT)+"."+format.extension;
            File out=new File(dir,name);
            try(OutputStream stream=new BufferedOutputStream(new FileOutputStream(out))){long clipped=ExportCodec.encode(new File[]{source},n,new float[]{1},stream,format,new AtomicBoolean(),p->{});if(clipped!=0)throw new AssertionError();}
            if(out.length()==0)throw new AssertionError("Empty file "+name);
            System.out.println(format+" "+out.length());
        }
    }
}
