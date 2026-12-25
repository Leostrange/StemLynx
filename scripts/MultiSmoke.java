package io.leostrange.uvr;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class MultiSmoke {
    public static void main(String[] args)throws Exception{
        File dir=new File(args[0]),modelDir=new File(args[1]);dir.mkdirs();
        String[] names={"kuielab_b_vocals.onnx","kuielab_b_bass.onnx","kuielab_b_drums.onnx"};
        String[] hashes={"6b31de20e84392859a3d09d43f089515","c3b29bdce8c4fa17ec609e16220330ab","4910e7827f335048bdac11fa967772f9"};
        ModelConfig[] configs={new ModelConfig(6144,2048,256,1.035f,"Vocals"),new ModelConfig(16384,2048,256,1.035f,"Bass"),new ModelConfig(4096,2048,128,1.035f,"Drums")};
        File[] models=new File[3];for(int i=0;i<3;i++){models[i]=new File(modelDir,names[i]);if(!ModelConfig.hash(models[i]).equals(hashes[i]))throw new AssertionError(names[i]);}
        File pcm=new File(dir,"test.pcm");File[] out=new File[4];for(int i=0;i<4;i++)out[i]=new File(dir,MultiSeparator.STEMS[i]+".wav");
        int n=22050;
        try(DataOutputStream s=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(pcm)))){
            for(int i=0;i<n;i++){float l=(float)(.1*Math.sin(i*.15)),r=(float)(.1*Math.sin(i*.21));s.writeInt(Integer.reverseBytes(Float.floatToIntBits(l)));s.writeInt(Integer.reverseBytes(Float.floatToIntBits(r)));}
        }
        MultiSeparator.run(models,configs,pcm,n,out,dir,2,Separator.Quality.FAST,new AtomicBoolean(),(v,s)->System.out.println(v+" "+s));
        RandomAccessFile[] in=new RandomAccessFile[4];long[] energy=new long[4];int max=0;
        try{
            for(int i=0;i<4;i++){if(out[i].length()!=44+n*4L)throw new AssertionError("length "+i);in[i]=new RandomAccessFile(out[i],"r");in[i].seek(44);}
            for(int i=0;i<n;i++)for(int c=0;c<2;c++){
                int sum=0;for(int k=0;k<4;k++){int sample=Short.reverseBytes(in[k].readShort());sum+=sample;energy[k]+=Math.abs(sample);}
                int expected=Wav.pcm((float)(.1*Math.sin(i*(c==0?.15:.21))));max=Math.max(max,Math.abs(sum-expected));
            }
            if(max>3)throw new AssertionError("reconstruction="+max);
            for(long x:energy)if(x==0)throw new AssertionError("zero energy");
            System.out.println("MULTI SMOKE PASS frames="+n+" max_error_lsb="+max+" energy="+java.util.Arrays.toString(energy));
        }finally{for(RandomAccessFile r:in)if(r!=null)r.close();}
    }
}
