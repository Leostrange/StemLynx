package io.leostrange.uvr;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class DemucsSmoke {
    public static void main(String[] args)throws Exception{
        File dir=new File(args[1]);dir.mkdirs();File pcm=new File(dir,"input.pcm");
        int frames=44100;
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(pcm)))){
            for(int i=0;i<frames;i++){float x=(float)(0.05*Math.sin(2*Math.PI*437*i/44100.0));out.writeInt(Integer.reverseBytes(Float.floatToIntBits(x)));out.writeInt(Integer.reverseBytes(Float.floatToIntBits(x*.8f)));}
        }
        File[] files=new File[4];for(int i=0;i<4;i++)files[i]=new File(dir,DemucsSeparator.STEMS[i]+".wav");
        DemucsSeparator.run(new File(args[0]),pcm,frames,files,2,Separator.Quality.BALANCED,new AtomicBoolean(),(p,s)->System.out.println(p+" "+s));
        for(File f:files){if(f.length()!=44+frames*4L)throw new AssertionError(f);System.out.println(f.getName()+" "+f.length());}
        System.out.println("PASS");
    }
}
