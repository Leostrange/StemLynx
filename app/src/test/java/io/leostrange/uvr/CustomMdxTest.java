package io.leostrange.uvr;
import org.junit.Test;
import java.io.IOException;
import static org.junit.Assert.*;
public class CustomMdxTest {
    @Test public void acceptsFixedSpectralDimensionsAndDynamicBatch()throws Exception{
        CustomMdx.Shape s=CustomMdx.shape(new long[]{-1,4,3072,256},new long[]{1,4,3072,256},true);
        assertEquals(3072,s.freq);assertEquals(256,s.frames);assertEquals(4*3072*256,s.values());assertEquals(6142,s.minFft());
        ModelConfig cfg=CustomMdx.config(s,7680,1.043f,"Vocals");assertEquals("Instrumental",cfg.other());
    }
    private void rejects(long[] in,long[] out,boolean floats){
        try{CustomMdx.shape(in,out,floats);fail("accepted bad shape");}catch(IOException expected){}
    }
    @Test public void rejectsWrongRankDynamicFreqTimeOrMismatch(){
        long[] typical={1,4,2048,256};
        rejects(new long[]{1,2,44100},typical,true);
        rejects(new long[]{1,4,-1,256},typical,true);
        rejects(typical,new long[]{1,4,2048,-1},true);
        rejects(typical,new long[]{1,4,2048,128},true);
        rejects(new long[]{2,4,2048,256},typical,true);
        rejects(typical,typical,false);
    }
    @Test public void rejectsOversizedOrImpossibleSpectra(){
        long[] tooBig={1,4,8193,512},impossible={1,4,8193,16},huge={1,4,Long.MAX_VALUE,Long.MAX_VALUE};
        rejects(tooBig,tooBig,true);rejects(impossible,impossible,true);rejects(huge,huge,true);
    }
    @Test public void requiresExplicitCompatibleParameters()throws Exception{
        CustomMdx.Shape s=CustomMdx.shape(new long[]{1,4,2048,256},new long[]{1,4,2048,256},true);
        for(int fft:new int[]{0,2048,4095,17000})try{CustomMdx.config(s,fft,1,"Vocals");fail();}catch(IllegalArgumentException expected){}
        for(float gain:new float[]{0,Float.NaN,Float.POSITIVE_INFINITY,6})try{CustomMdx.config(s,4096,gain,"Vocals");fail();}catch(IllegalArgumentException expected){}
        try{CustomMdx.config(s,4096,1,"");fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void serializedConfigValidatesAndRoundTrips(){
        ModelConfig c=new ModelConfig(7680,3072,256,1.043f,"Vocals");
        ModelConfig d=CustomMdx.decode(CustomMdx.encode(c));assertNotNull(d);assertEquals(c.fft,d.fft);assertEquals(c.freq,d.freq);assertEquals(c.frames,d.frames);assertEquals(c.compensation,d.compensation,0);assertEquals(c.stem,d.stem);
        assertNull(CustomMdx.decode("4096,2048,256,NaN,Vocals"));assertNull(CustomMdx.decode("4096,2048,256,1,Unknown"));assertNull(CustomMdx.decode("broken"));
    }
    @Test public void preflightMemoryGuard(){
        assertFalse(CustomMdx.ram(CustomMdx.MIN_RAM-1,false));assertTrue(CustomMdx.ram(CustomMdx.MIN_RAM,false));assertFalse(CustomMdx.ram(4*CpuProfile.GIB,true));
    }
}
