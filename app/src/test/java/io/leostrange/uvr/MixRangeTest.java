package io.leostrange.uvr;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

public class MixRangeTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    interface Signal {int sample(int i);}
    File track(int frames,Signal signal)throws Exception{
        File file=temp.newFile();try(DataOutputStream out=new DataOutputStream(new FileOutputStream(file))){
            Wav.header(out,frames*4L);for(int i=0;i<frames;i++){int x=signal.sample(i);for(int c=0;c<2;c++){out.writeByte(x);out.writeByte(x>>8);}}
        }return file;
    }
    byte[] render(File[] f,MixRange range,MixDsp.Spec spec)throws Exception{
        ByteArrayOutputStream o=new ByteArrayOutputStream();MixRenderer.render(f,range,spec,o,new AtomicBoolean(),p->{});return o.toByteArray();
    }
    int sample(byte[] b,int index){return (short)((b[44+index*2]&255)|(b[45+index*2]<<8));}
    @Test public void exactFragmentNeutralAndEffects()throws Exception{
        int n=10000,a=3301,z=8303;File f=track(n,i->(int)(5000*Math.sin(i*.27)));
        for(MixDsp.Spec spec:new MixDsp.Spec[]{MixDsp.Spec.neutral(new float[]{1}),new MixDsp.Spec(new float[]{.9f},new float[]{.3f},new float[]{3,4,-2},4000,2000)}){
            byte[] full=render(new File[]{f},MixRange.full(n),spec),cut=render(new File[]{f},new MixRange(a,z,n,false),spec);
            assertEquals(44+4*(z-a),cut.length);assertArrayEquals(Arrays.copyOfRange(full,44+a*4,44+z*4),Arrays.copyOfRange(cut,44,cut.length));
        }
    }
    @Test public void normalizationPreventsOverload()throws Exception{
        File f=track(5000,i->24000);File[] files={f,f};MixDsp.Spec spec=MixDsp.Spec.neutral(new float[]{1,1});
        assertEquals(32767,sample(render(files,MixRange.full(5000),spec),0));
        ByteArrayOutputStream o=new ByteArrayOutputStream();assertEquals(0,MixRenderer.render(files,new MixRange(0,5000,5000,true),spec,o,new AtomicBoolean(),p->{}));
        assertEquals(Math.round(32767*Math.pow(10,-1/20d)),sample(o.toByteArray(),0));
    }
    @Test public void analyzesSelectedRangeOnly()throws Exception{
        File f=track(5000,i->i<2500?32000:10000);
        byte[] b=render(new File[]{f},new MixRange(2500,5000,5000,true),MixDsp.Spec.neutral(new float[]{1}));
        assertEquals(29204,sample(b,0));
    }
    @Test public void cappedBoostAndSilence(){
        assertEquals(Math.pow(10,.6),MixRange.normalizationGain(10),1e-10);assertEquals(1,MixRange.normalizationGain(0),0);
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsEmptyRange(){new MixRange(3,3,200,false);}
    @Test public void cancelAnalysisBeforeWriting()throws Exception{
        File f=track(20000,i->1000);ByteArrayOutputStream o=new ByteArrayOutputStream();AtomicBoolean stop=new AtomicBoolean();
        try{MixRenderer.render(new File[]{f},new MixRange(0,20000,20000,true),MixDsp.Spec.neutral(new float[]{1}),o,stop,p->stop.set(true));fail();}
        catch(InterruptedIOException expected){assertEquals(0,o.size());}
    }
    @Test public void peakDecayAndLatchedClipping(){
        PeakMeter meter=new PeakMeter();meter.update(65536,3,1000000000L);assertEquals(2,meter.level(1000000000L),1e-9);
        assertEquals(6.0206,PeakMeter.db(2),.001);assertTrue(meter.level(2000000000L)<.2);assertEquals(3,meter.clipped());meter.clear();assertEquals(0,meter.clipped());assertEquals(0,meter.level(2000000000L),0);
    }
}
