package io.leostrange.uvr;

import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

public class ParametricEqTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    static byte[] tone(int n,double hz){
        byte[] bytes=new byte[n*4];for(int i=0;i<n;i++){int x=(int)Math.round(1500*Math.sin(2*Math.PI*hz*i/44100));for(int c=0;c<2;c++){bytes[4*i+c*2]=(byte)x;bytes[4*i+c*2+1]=(byte)(x>>8);}}return bytes;
    }
    static MixDsp.Spec single(float[] param){return new MixDsp.Spec(new float[]{1},new float[1],new float[3],0,0,0,false,param);}
    @Test public void zeroGainExactEvenWithDifferentQAndFrequency(){
        byte[] src=tone(4096,998);float[] param=ParametricEq.defaults(1);param[1]=0;param[2]=5;param[4]=11;param[5]=4;
        short[] original=new short[8192],modified=new short[8192];
        new MixDsp.Processor(MixDsp.Spec.neutral(new float[]{1})).mix(new byte[][]{src},original,original.length,0,4096);
        new MixDsp.Processor(single(param)).mix(new byte[][]{src},modified,modified.length,0,4096);
        assertArrayEquals(original,modified);
    }
    static double energy(double hz,float[] param){
        byte[] src=tone(44100,hz);short[] out=new short[88200];new MixDsp.Processor(single(param)).mix(new byte[][]{src},out,out.length,0,44100);
        double energy=0;for(int i=44100;i<out.length;i++)energy+=(double)out[i]*out[i];return energy;
    }
    @Test public void centerFrequencyAndQAreEffective(){
        float[] p=ParametricEq.defaults(1),off=p.clone();p[0]=6;p[1]=4;p[2]=5;
        double center=energy(500,p)/energy(500,off),away=energy(2000,p)/energy(2000,off);
        assertEquals(Math.pow(10,.6),center,.03);assertTrue(away<1.1);
        p[2]=0;assertTrue(energy(1000,p)/energy(1000,off)>1.3);
        p[0]=-6;assertEquals(Math.pow(10,-.6),energy(500,p)/energy(500,off),.01);
    }
    @Test public void twoBandsStayContinuousAndCropMatches()throws Exception{
        int n=12000,a=3456,z=11000;byte[] b=tone(n,500);float[] p=ParametricEq.defaults(1);p[0]=9;p[2]=4;p[3]=-8;p[4]=2;
        File f=temp.newFile();try(DataOutputStream out=new DataOutputStream(new FileOutputStream(f))){Wav.header(out,n*4L);out.write(b);}
        ByteArrayOutputStream full=new ByteArrayOutputStream(),cut=new ByteArrayOutputStream();
        MixRenderer.render(new File[]{f},MixRange.full(n),single(p),full,new AtomicBoolean(),v->{});
        MixRenderer.render(new File[]{f},new MixRange(a,z,n,false),single(p),cut,new AtomicBoolean(),v->{});
        assertArrayEquals(Arrays.copyOfRange(full.toByteArray(),44+a*4,44+z*4),Arrays.copyOfRange(cut.toByteArray(),44,cut.size()));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsInvalidFrequency(){float[] p=ParametricEq.defaults(1);p[1]=20;single(p);}
    @Test(expected=IllegalArgumentException.class) public void rejectsInvalidQ(){float[] p=ParametricEq.defaults(1);p[2]=Float.NaN;single(p);}
    @Test public void presetV4AndV3Migration()throws Exception{
        File dir=temp.newFolder();float[] p=ParametricEq.defaults(2);p[0]=8;p[4]=3;
        MixerPreset.write(dir,new MixerPreset(new float[]{.5f,1},new boolean[2],new boolean[2],99,new float[2],new float[6],0,0,0,44100,false,2,true,p));
        MixerPreset loaded=MixerPreset.read(dir,2,44100);assertArrayEquals(p,loaded.param,0);assertTrue(loaded.limiter);
        try(RandomAccessFile r=new RandomAccessFile(new File(dir,MixerPreset.NAME),"rw")){r.seek(0);r.writeInt(0x53544d33);r.setLength(r.length()-p.length*4);}
        loaded=MixerPreset.read(dir,2,44100);assertArrayEquals(ParametricEq.defaults(2),loaded.param,0);assertEquals(2,loaded.compressor);assertTrue(loaded.limiter);assertEquals(.5f,loaded.volumes[0],0);assertEquals(99,loaded.position);
    }
    @Test public void libraryRoundTripLayoutAndEffectsOnly()throws Exception{
        String[] stems={"Vocals","Instrumental"};float[] p=ParametricEq.defaults(2);p[3]=-5;p[4]=5;
        MixDsp.Spec spec=new MixDsp.Spec(new float[]{.3f,0},new float[]{.1f,0},new float[]{0,1,2,0,0,0},22050,0,2,true,p);
        EffectPresetLibrary lib=new EffectPresetLibrary();lib.add(new EffectPresetLibrary.Entry("Вокал",stems,spec));lib=EffectPresetLibrary.decode(lib.encode());
        assertTrue(lib.matching(new String[]{"Instrumental","Vocals"}).isEmpty());assertTrue(lib.matching(new String[]{"Drums","Bass"}).isEmpty());
        EffectPresetLibrary.Entry entry=lib.matching(stems).get(0);assertEquals("Вокал",entry.name);assertArrayEquals(new float[]{1,1},entry.spec.gains,0);assertArrayEquals(p,entry.spec.param,0);assertTrue(entry.spec.limiter);
        File dir=temp.newFolder();MixerState state=new MixerState();state.select(new JobStore.Result("test","song",stems,new File[]{new File(dir,"a"),new File(dir,"b")},44100));
        state.volume(0,.42f);state.toggleMute(1);state.seek(2500);state.applyEffects(entry.spec);
        MixerState.Snapshot s=state.snapshot();assertEquals(.42f,s.volumes[0],0);assertTrue(s.mute[1]);assertEquals(2500,s.position);assertArrayEquals(p,s.param,0);assertEquals(22050,s.fadeIn);
        lib.remove(entry);assertTrue(EffectPresetLibrary.decode(lib.encode()).matching(stems).isEmpty());
    }
    @Test public void duplicateAndBrokenLibrary(){
        String[] stems={"V","I"};EffectPresetLibrary lib=new EffectPresetLibrary();lib.add(new EffectPresetLibrary.Entry("Test",stems,MixDsp.Spec.neutral(new float[]{1,1})));
        try{lib.add(new EffectPresetLibrary.Entry("test",stems,MixDsp.Spec.neutral(new float[]{1,1})));fail();}catch(IllegalArgumentException expected){}
        assertTrue(EffectPresetLibrary.decode("not valid base64").matching(stems).isEmpty());
    }
}
