package io.leostrange.uvr;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class ModelSmoke {
    public static void main(String[] args)throws Exception{
        File model=new File(args[0]),dir=new File(args[1]);
        if(!ModelConfig.hash(model).equals("53c4baf4d12c3e6c3831bb8f5b532b93"))throw new AssertionError("model hash");
        File pcm=new File(dir,"test.pcm"), a=new File(dir,"primary.wav"),b=new File(dir,"residual.wav");
        int n=44100;
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(pcm)))){
            for(int i=0;i<n;i++){float l=(float)(.1*Math.sin(i*.15)),r=(float)(.1*Math.sin(i*.21));out.writeInt(Integer.reverseBytes(Float.floatToIntBits(l)));out.writeInt(Integer.reverseBytes(Float.floatToIntBits(r)));}
        }
        Separator.run(model,new ModelConfig(7680,3072,256,1.043f,"Vocals"),pcm,n,a,b,2,Separator.Quality.HIGH,new AtomicBoolean(),(v,s)->System.out.println(v+" "+s));
        if(a.length()!=44+4L*n||b.length()!=44+4L*n)throw new AssertionError("wrong length");
        try(RandomAccessFile ra=new RandomAccessFile(a,"r");RandomAccessFile rb=new RandomAccessFile(b,"r")){
            ra.seek(44);rb.seek(44);int max=0;long sum=0;
            for(int i=0;i<n;i++){
                for(int c=0;c<2;c++){int p=Short.toUnsignedInt(Short.reverseBytes(ra.readShort()));if(p>32767)p-=65536;int q=Short.toUnsignedInt(Short.reverseBytes(rb.readShort()));if(q>32767)q-=65536;int expected=Wav.pcm((float)(.1*Math.sin(i*(c==0?.15:.21))));max=Math.max(max,Math.abs(expected-(p+q)));sum+=Math.abs(p);}
            }
            if(max>2||sum==0)throw new AssertionError("reconstruction="+max+" energy="+sum);
            System.out.println("SMOKE PASS samples="+n+" reconstruction_max_lsb="+max+" primary_energy="+sum);
        }
    }
}
