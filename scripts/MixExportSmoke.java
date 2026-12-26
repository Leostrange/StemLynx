package io.leostrange.uvr;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Bounded-heap integration test, using synthetic PCM fixtures only. */
public class MixExportSmoke {
    public static void main(String[] args)throws Exception{
        File dir=new File(args[0]);dir.mkdirs();
        int frames=44100*120;
        File[] source=new File[4];File dest=new File(dir,"mix.wav");
        try{
            for(int t=0;t<source.length;t++){
                source[t]=new File(dir,"track"+t+".wav");
                try(Wav out=new Wav(source[t])){for(int i=0;i<frames;i++){int v=(i%127-63)*(t+1);out.add(v/32768f,-v/32768f);}}
            }
            float[] gains=PcmMixer.gains(new float[]{1,.5f,1,.25f},new boolean[]{false,false,true,false},new boolean[]{false,true,true,true});
            try(OutputStream out=new BufferedOutputStream(new FileOutputStream(dest),65536)){
                if(MixRenderer.render(source,frames,gains,out,new AtomicBoolean(),p->{})!=0)throw new AssertionError("Unexpected clipping");
            }
            if(dest.length()!=44+4L*frames)throw new AssertionError("Incorrect length");
            try(RandomAccessFile r=new RandomAccessFile(dest,"r")){
                for(long i:new long[]{0,4095,4096,frames/2,frames-1}){
                    r.seek(44+4*i);int expected=(int)(i%127-63)*2;
                    if(Short.reverseBytes(r.readShort())!=expected||Short.reverseBytes(r.readShort())!=-expected)throw new AssertionError("Sample mismatch");
                }
            }
            System.out.println("EXPORT PASS 120 seconds, "+dest.length()+" bytes, JVM max heap "+Runtime.getRuntime().maxMemory());
        }finally{for(File f:source)if(f!=null)f.delete();dest.delete();}
    }
}
