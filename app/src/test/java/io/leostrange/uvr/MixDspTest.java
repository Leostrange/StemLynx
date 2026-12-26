package io.leostrange.uvr;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;

public class MixDspTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private byte[] tone(int frames,int freq){
        byte[] b=new byte[frames*4];for(int i=0;i<frames;i++){short s=(short)Math.round(3000*Math.sin(2*Math.PI*freq*i/44100d));for(int c=0;c<2;c++){int k=i*4+c*2;b[k]=(byte)s;b[k+1]=(byte)(s>>8);}}return b;
    }
    private byte[] constant(int frames,int sample){byte[] b=new byte[frames*4];for(int i=0;i<b.length;i+=2){b[i]=(byte)sample;b[i+1]=(byte)(sample>>8);}return b;}
    @Test public void neutralIsBitExact(){
        byte[][] src={tone(1234,1000),tone(1234,401)};float[] gain={.7f,.4f};short[] a=new short[2468],b=new short[2468];
        PcmMixer.mix(src,gain,a,a.length);new MixDsp.Processor(MixDsp.Spec.neutral(gain)).mix(src,b,b.length,0,1234);assertArrayEquals(a,b);
    }
    @Test public void stereoBalance(){
        short[] out=new short[8];new MixDsp.Processor(new MixDsp.Spec(new float[]{1},new float[]{1},new float[3],0,0)).mix(new byte[][]{constant(4,4000)},out,8,0,4);
        for(int i=0;i<8;i+=2){assertEquals(0,out[i]);assertEquals(4000,out[i+1]);}
    }
    @Test public void fadesStartAndEndAtZero(){
        short[] out=new short[20];new MixDsp.Processor(new MixDsp.Spec(new float[]{1},new float[1],new float[3],4,4)).mix(new byte[][]{constant(10,3000)},out,20,0,10);
        assertEquals(0,out[0]);assertEquals(1000,out[2]);assertEquals(3000,out[8]);assertEquals(1000,out[16]);assertEquals(0,out[18]);
    }
    @Test public void midEqBoostAndCut(){
        byte[][] src={tone(44100,1000)};double[] energy=new double[3];int i=0;
        for(float db:new float[]{-6,0,6}){short[] out=new short[88200];new MixDsp.Processor(new MixDsp.Spec(new float[]{1},new float[1],new float[]{0,db,0},0,0)).mix(src,out,out.length,0,44100);
            for(int j=22050;j<out.length;j++)energy[i]+=out[j]*(double)out[j];i++;}
        assertTrue(energy[0]/energy[1]<.3);assertTrue(energy[2]/energy[1]>3.5);
    }
    @Test public void filterStateContinuousAcrossBlocks(){
        byte[] data=tone(9000,500);MixDsp.Spec spec=new MixDsp.Spec(new float[]{1},new float[]{-.3f},new float[]{4,-2,3},300,300);
        short[] whole=new short[18000],a=new short[8000],b=new short[10000];new MixDsp.Processor(spec).mix(new byte[][]{data},whole,18000,0,9000);
        MixDsp.Processor p=new MixDsp.Processor(spec);p.mix(new byte[][]{Arrays.copyOfRange(data,0,16000)},a,a.length,0,9000);p.update(spec);p.mix(new byte[][]{Arrays.copyOfRange(data,16000,data.length)},b,b.length,4000,9000);
        assertArrayEquals(Arrays.copyOfRange(whole,0,8000),a);assertArrayEquals(Arrays.copyOfRange(whole,8000,18000),b);
    }
    @Test public void exportedWavMatchesDsp()throws Exception{
        int frames=5000;byte[] data=tone(frames,1200);File f=temp.newFile();try(DataOutputStream s=new DataOutputStream(new FileOutputStream(f))){Wav.header(s,frames*4L);s.write(data);}
        MixDsp.Spec spec=new MixDsp.Spec(new float[]{1},new float[]{.4f},new float[]{3,2,-1},300,200);
        ByteArrayOutputStream out=new ByteArrayOutputStream();ExportCodec.encode(new File[]{f},frames,spec,out,ExportFormat.WAV,new AtomicBoolean(),p->{});
        short[] expected=new short[frames*2];new MixDsp.Processor(spec).mix(new byte[][]{data},expected,expected.length,0,frames);
        byte[] result=out.toByteArray();assertEquals(44+frames*4,result.length);for(int i=0;i<expected.length;i++)assertEquals(expected[i],(short)((result[44+i*2]&255)|(result[45+i*2]<<8)));
    }
    @Test public void extendedPresetAndLoop()throws Exception{
        File dir=temp.newFolder();MixerPreset.write(dir,new MixerPreset(new float[]{1,1},new boolean[2],new boolean[2],200,new float[]{.4f,-.2f},new float[]{1,2,3,-1,-2,-3},22050,44100,11025,33075,true));
        MixerPreset p=MixerPreset.read(dir,2,44100);assertArrayEquals(new float[]{.4f,-.2f},p.pan,0);assertEquals(22050,p.fadeIn);assertTrue(p.loop);assertEquals(33075,p.loopEnd);
        assertFalse(LoopRange.valid(0,100,44100));assertTrue(LoopRange.valid(11025,33075,44100));assertEquals(33075,LoopRange.limit(true,33075,44100));
    }
    @Test public void readsLegacyPreset()throws Exception{
        File dir=temp.newFolder();try(DataOutputStream out=new DataOutputStream(new FileOutputStream(new File(dir,MixerPreset.NAME)))){out.writeInt(0x53544d31);out.writeInt(2);out.writeLong(31);out.writeFloat(.6f);out.writeBoolean(false);out.writeBoolean(true);out.writeFloat(1);out.writeBoolean(true);out.writeBoolean(false);}
        MixerPreset p=MixerPreset.read(dir,2,100);assertEquals(.6f,p.volumes[0],0);assertTrue(p.solo[0]);assertEquals(31,p.position);assertArrayEquals(new float[2],p.pan,0);assertFalse(p.loop);
    }
    @Test public void loopStateRestartsAtAAndManualSeekExits()throws Exception{
        File dir=temp.newFolder();File[] files={new File(dir,"stem0.wav"),new File(dir,"stem1.wav")};
        MixerState state=new MixerState();state.select(new JobStore.Result("test","test",new String[]{"V","I"},files,100000));
        state.seek(22050);assertTrue(state.markLoop(true));state.seek(66150);assertTrue(state.markLoop(false));assertTrue(state.toggleLoop());
        MixerState.Snapshot s=state.snapshot();assertTrue(s.loop);assertEquals(22050,s.position);
        state.loopBack("test",s.revision);assertEquals(22050,state.snapshot().position);assertTrue(state.snapshot().revision>s.revision);
        state.seek(80000);assertFalse(state.snapshot().loop);
    }
    @Test public void extremeEqReportsClippingWithoutWrap(){
        byte[][] data={constant(44100,30000),constant(44100,30000)};short[] out=new short[88200];
        MixDsp.Spec spec=new MixDsp.Spec(new float[]{1,1},new float[2],new float[]{12,12,12,12,12,12},0,0);
        int clipped=new MixDsp.Processor(spec).mix(data,out,out.length,0,44100);
        assertTrue(clipped>0);assertEquals(32767,out[out.length-1]);
    }
}
