package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class MixRendererTest {
    private static File track(int frames,short left,short right)throws IOException{
        File f=File.createTempFile("mix-test-",".wav");
        try(Wav w=new Wav(f)){for(int i=0;i<frames;i++)w.add(left/32768f,right/32768f);}
        return f;
    }
    private static ByteBuffer data(ByteArrayOutputStream o,int frames){byte[] b=o.toByteArray();assertEquals(44+frames*4,b.length);assertEquals("RIFF",new String(b,0,4,java.nio.charset.StandardCharsets.US_ASCII));ByteBuffer r=ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);assertEquals(frames*4+36,r.getInt(4));assertEquals(44100,r.getInt(24));assertEquals(frames*4,r.getInt(40));r.position(44);return r;}
    @Test public void exportMatchesPreviewAcrossBlocks()throws Exception{
        int n=MixRenderer.BLOCK+7;File a=track(n,(short)12000,(short)-10000),b=track(n,(short)4000,(short)6000);
        try{
            ByteArrayOutputStream o=new ByteArrayOutputStream();
            float[] gains=PcmMixer.gains(new float[]{.5f,.25f},new boolean[]{false,false},new boolean[]{false,false});
            assertEquals(0,MixRenderer.render(new File[]{a,b},n,gains,o,new AtomicBoolean(),p->{}));
            ByteBuffer d=data(o,n);for(int i=0;i<n;i++){assertEquals(7000,d.getShort());assertEquals(-3500,d.getShort());}
            assertEquals(0,d.remaining());
        }finally{a.delete();b.delete();}
    }
    @Test public void fourTrackSoloAndMute()throws Exception{
        int n=5;File[] f=new File[4];for(int i=0;i<4;i++)f[i]=track(n,(short)(1000*(i+1)),(short)(-1000*(i+1)));
        try{ByteArrayOutputStream o=new ByteArrayOutputStream();float[] g=PcmMixer.gains(new float[]{1,.5f,1,1},new boolean[]{false,false,true,false},new boolean[]{false,true,true,false});
            assertEquals(0,MixRenderer.render(f,n,g,o,new AtomicBoolean(),p->{}));ByteBuffer d=data(o,n);
            for(int i=0;i<n;i++){assertEquals(1000,d.getShort());assertEquals(-1000,d.getShort());}
        }finally{for(File x:f)x.delete();}
    }
    @Test public void saturationCountAndSilence()throws Exception{
        File a=track(3,(short)30000,(short)-30000),b=track(3,(short)30000,(short)-30000);
        try{ByteArrayOutputStream o=new ByteArrayOutputStream();
            assertEquals(6,MixRenderer.render(new File[]{a,b},3,new float[]{1,1},o,new AtomicBoolean(),p->{}));
            ByteBuffer d=data(o,3);for(int i=0;i<3;i++){assertEquals(32767,d.getShort());assertEquals(-32768,d.getShort());}
            o.reset();assertEquals(0,MixRenderer.render(new File[]{a,b},3,new float[]{0,0},o,new AtomicBoolean(),p->{}));
            d=data(o,3);while(d.hasRemaining())assertEquals(0,d.getShort());
        }finally{a.delete();b.delete();}
    }
    @Test public void cancellationBeforeExportWritesNothing()throws Exception{
        File a=track(3,(short)1,(short)1);ByteArrayOutputStream o=new ByteArrayOutputStream();
        try{try{MixRenderer.render(new File[]{a,a},3,new float[]{1,1},o,new AtomicBoolean(true),p->{});fail();}catch(InterruptedIOException expected){assertEquals(0,o.size());}}finally{a.delete();}
    }
    @Test public void cancellationDuringExportStopsAtBlock()throws Exception{
        int n=3*MixRenderer.BLOCK;File a=track(n,(short)1,(short)-1);ByteArrayOutputStream o=new ByteArrayOutputStream();AtomicBoolean stop=new AtomicBoolean();
        try{try{MixRenderer.render(new File[]{a,a},n,new float[]{1,1},o,stop,p->stop.set(true));fail();}catch(InterruptedIOException expected){assertEquals(44+4*MixRenderer.BLOCK,o.size());}}finally{a.delete();}
    }
    @Test public void rejectsWrongHeaderBeforeWriting()throws Exception{
        File a=track(3,(short)1,(short)1);ByteArrayOutputStream o=new ByteArrayOutputStream();
        try{try(RandomAccessFile r=new RandomAccessFile(a,"rw")){r.seek(24);r.writeInt(0);}
            try{MixRenderer.render(new File[]{a,a},3,new float[]{1,1},o,new AtomicBoolean(),p->{});fail();}catch(IOException expected){assertEquals(0,o.size());}
        }finally{a.delete();}
    }
}
