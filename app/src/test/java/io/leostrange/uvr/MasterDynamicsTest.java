package io.leostrange.uvr;

import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

public class MasterDynamicsTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    static byte[] stereo(int n,int l,int r){
        byte[] b=new byte[n*4];for(int i=0;i<n;i++){int k=i*4;b[k]=(byte)l;b[k+1]=(byte)(l>>8);b[k+2]=(byte)r;b[k+3]=(byte)(r>>8);}return b;
    }
    static MixDsp.Spec spec(int mode,boolean limit){return new MixDsp.Spec(new float[]{1,1},new float[2],new float[6],0,0,mode,limit);}
    @Test public void instantaneousStereoLinkedLimiter(){
        byte[] a=stereo(100,30000,-15000);short[] out=new short[200];MixDsp.Processor p=new MixDsp.Processor(spec(0,true));
        assertEquals(0,p.mix(new byte[][]{a,a},out,out.length,0,100));
        for(int i=0;i<200;i+=2){assertEquals(Math.round(MasterDynamics.CEILING),out[i]);assertEquals(-out[i]/2,out[i+1],1);}
        assertTrue(p.peak()<=MasterDynamics.CEILING+1e-8);
    }
    @Test public void compressorSettlesAndReleases(){
        MasterDynamics d=new MasterDynamics();d.configure(2,false);
        double initial=d.gain(32768),settled=initial;
        for(int i=0;i<44100;i++)settled=d.gain(32768);
        assertTrue(initial>.99);assertEquals(Math.pow(Math.pow(10,-18/20d),2/3d),settled,1e-6);
        double release=d.gain(100);assertTrue(release>settled&&release<.3);
        for(int i=0;i<44100;i++)release=d.gain(100);
        assertTrue(release>.999);
    }
    @Test public void repeatedConfigureKeepsHistoryAndModeSwitchResets(){
        MasterDynamics d=new MasterDynamics();d.configure(3,true);double gain=d.gain(60000);d.configure(3,true);
        assertTrue(d.gain(60000)<=gain);double quieter=d.gain(1000);assertTrue(quieter<.5);
        d.configure(0,false);assertEquals(1,d.gain(60000),0);
    }
    @Test public void blockContinuity(){
        int n=8000,a=1234;byte[] b=stereo(n,29000,-20000);byte[][] src={b,b};
        MixDsp.Spec spec=spec(2,true);short[] whole=new short[n*2],one=new short[a*2],two=new short[(n-a)*2];
        new MixDsp.Processor(spec).mix(src,whole,whole.length,0,n);
        MixDsp.Processor p=new MixDsp.Processor(spec);byte[] first=Arrays.copyOfRange(b,0,a*4),second=Arrays.copyOfRange(b,a*4,b.length);
        p.mix(new byte[][]{first,first},one,one.length,0,n);p.update(spec);p.mix(new byte[][]{second,second},two,two.length,a,n);
        assertArrayEquals(Arrays.copyOfRange(whole,0,a*2),one);assertArrayEquals(Arrays.copyOfRange(whole,a*2,whole.length),two);
    }
    @Test public void exportCropPreservesDynamicsHistory()throws Exception{
        int n=11000,a=3600,z=9900;File f=temp.newFile();
        try(DataOutputStream out=new DataOutputStream(new FileOutputStream(f))){Wav.header(out,n*4L);out.write(stereo(a,32000,17000));out.write(stereo(n-a,5000,-1500));}
        File[] files={f,f};MixDsp.Spec spec=spec(3,true);ByteArrayOutputStream full=new ByteArrayOutputStream(),clip=new ByteArrayOutputStream();
        MixRenderer.render(files,MixRange.full(n),spec,full,new AtomicBoolean(),p->{});
        assertEquals(0,MixRenderer.render(files,new MixRange(a,z,n,false),spec,clip,new AtomicBoolean(),p->{}));
        assertArrayEquals(Arrays.copyOfRange(full.toByteArray(),44+a*4,44+z*4),Arrays.copyOfRange(clip.toByteArray(),44,clip.size()));
        ByteArrayOutputStream normalized=new ByteArrayOutputStream();
        assertEquals(0,MixRenderer.render(files,new MixRange(a,z,n,true),spec,normalized,new AtomicBoolean(),p->{}));
        byte[] data=normalized.toByteArray();for(int i=44;i<data.length;i+=2)assertTrue(Math.abs((short)((data[i]&255)|(data[i+1]<<8)))<=Math.round(MasterDynamics.CEILING));
    }
    @Test public void presetV3AndLegacyV2()throws Exception{
        File dir=temp.newFolder();MixerPreset.write(dir,new MixerPreset(new float[]{.7f,1},new boolean[2],new boolean[2],42,new float[2],new float[6],0,0,0,44100,false,2,true));
        MixerPreset p=MixerPreset.read(dir,2,44100);assertEquals(2,p.compressor);assertTrue(p.limiter);assertEquals(.7f,p.volumes[0],0);
        // Produce an exact V2 layout from the V4 record by removing the appended fields.
        try(RandomAccessFile r=new RandomAccessFile(new File(dir,MixerPreset.NAME),"rw")){r.seek(0);r.writeInt(0x53544d32);r.setLength(r.length()-5-2*ParametricEq.STRIDE*4);}
        p=MixerPreset.read(dir,2,44100);assertEquals(0,p.compressor);assertFalse(p.limiter);assertEquals(.7f,p.volumes[0],0);assertEquals(42,p.position);
    }
    @Test public void stateMasterPerResultAndReset()throws Exception{
        File dir=temp.newFolder();JobStore.Result r=new JobStore.Result("test","track",new String[]{"V","I"},new File[]{new File(dir,"a.wav"),new File(dir,"b.wav")},44100);
        MixerState s=new MixerState();s.select(r);s.master(3,true);s.persist();MixerState other=new MixerState();other.select(r);
        assertEquals(3,other.snapshot().spec().compressor);assertTrue(other.snapshot().spec().limiter);
        other.reset();assertEquals(0,other.snapshot().spec().compressor);assertFalse(other.snapshot().spec().limiter);
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsUnknownMode(){spec(4,true);}
}
