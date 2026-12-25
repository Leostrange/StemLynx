package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
public class PcmMixerTest {
    private static byte[] pcm(int... values){byte[] b=new byte[values.length*2];for(int i=0;i<values.length;i++){b[2*i]=(byte)values[i];b[2*i+1]=(byte)(values[i]>>8);}return b;}
    @Test public void alignedStereoSum(){short[] out=new short[4];PcmMixer.mix(new byte[][]{pcm(1000,-1000,2000,-2000),pcm(500,500,-500,-500)},new float[]{1,1},out,4);assertArrayEquals(new short[]{1500,-500,1500,-2500},out);}
    @Test public void muteSoloAndVolume(){assertArrayEquals(new float[]{0,.5f,0},PcmMixer.gains(new float[]{1,.5f,1},new boolean[]{false,false,true},new boolean[]{false,true,true}),0);}
    @Test public void saturatesWithoutWrap(){short[] out=new short[2];PcmMixer.mix(new byte[][]{pcm(30000,-30000),pcm(30000,-30000)},new float[]{1,1},out,2);assertArrayEquals(new short[]{32767,-32768},out);}
    @Test public void seekClamps(){assertEquals(44100,PcmMixer.toFrame(1000,100000));assertEquals(500,PcmMixer.toFrame(1000,500));assertEquals(0,PcmMixer.toFrame(-1000,500));}
    @Test public void waveformReadsAudioNotRandomData()throws Exception{File f=File.createTempFile("wave-test",".wav");try{try(Wav w=new Wav(f)){for(int i=0;i<64;i++)w.add(i<32?0:.5f,0);}float[] p=PcmMixer.peaks(f,64,2);assertArrayEquals(new float[]{0,.5f},p,.00001f);}finally{f.delete();}}
}
