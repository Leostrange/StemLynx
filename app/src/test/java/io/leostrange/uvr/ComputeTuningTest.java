package io.leostrange.uvr;
import org.junit.Test;
import java.io.*;
import java.util.Base64;
import static org.junit.Assert.*;
public class ComputeTuningTest {
    private static ComputeTuning.Sample cpu(){return ComputeTuning.Sample.empty().record(false,100).record(false,100);}
    @Test public void autoLearnsOnlyAfterTwoCpuSamples(){
        ComputeTuning.Sample s=ComputeTuning.Sample.empty();
        assertFalse(ComputeTuning.choose(2,false,true,true,s));
        s=s.record(false,100);assertFalse(ComputeTuning.choose(2,false,true,true,s));
        s=s.record(false,100);assertTrue(ComputeTuning.choose(2,false,true,true,s));
        s=s.record(true,80);assertTrue(ComputeTuning.choose(2,false,true,true,s));
        s=s.record(true,80);assertTrue(ComputeTuning.choose(2,false,true,true,s));
    }
    @Test public void slowOrMarginalXnnpackFallsBackToCpu(){
        assertFalse(ComputeTuning.choose(2,false,true,true,cpu().record(true,90).record(true,90)));
        assertFalse(ComputeTuning.choose(2,false,true,true,cpu().record(true,120).record(true,120)));
        assertTrue(ComputeTuning.choose(2,false,true,true,cpu().record(true,85).record(true,85)));
    }
    @Test public void useIsGuardedByRamTemperaturePowerAndDuration(){
        assertFalse(ComputeTuning.safe((long)(2.7*CpuProfile.GIB),false,0,false,0,882000));
        assertTrue(ComputeTuning.safe((long)(3.4*CpuProfile.GIB),false,1,false,0,882000));
        assertFalse(ComputeTuning.safe(4*CpuProfile.GIB,true,0,false,0,882000));
        assertFalse(ComputeTuning.safe(4*CpuProfile.GIB,false,2,false,0,882000));
        assertFalse(ComputeTuning.safe(4*CpuProfile.GIB,false,-1,false,0,882000));
        assertFalse(ComputeTuning.safe(4*CpuProfile.GIB,false,0,true,0,882000));
        assertFalse(ComputeTuning.safe(4*CpuProfile.GIB,false,0,false,1,882000));
        assertFalse(ComputeTuning.safe(4*CpuProfile.GIB,false,0,false,0,881999));
    }
    @Test public void pendingAndFailedNativeAttemptCannotAutoretry(){
        ComputeTuning.Sample s=cpu().begin();
        assertFalse(ComputeTuning.choose(2,false,true,true,s));
        assertFalse(ComputeTuning.choose(2,false,true,true,s.fail()));
        assertTrue(ComputeTuning.choose(2,false,true,true,s.cancel()));
        assertTrue(ComputeTuning.choose(2,false,true,true,s.fail().record(true,80)));
    }
    @Test public void manualIsPreservedButProviderMustBeSupported(){
        ComputeTuning.Sample s=cpu().fail();
        assertTrue(ComputeTuning.choose(1,false,true,false,s));assertFalse(ComputeTuning.choose(1,false,false,true,s));
        assertFalse(ComputeTuning.choose(1,true,true,true,s));assertFalse(ComputeTuning.choose(2,true,true,true,cpu()));
        assertFalse(ComputeTuning.choose(0,false,true,true,cpu()));
    }
    @Test public void profileKeysSeparateWorkloadsAndRecoveryRoundTrips()throws Exception{
        String a=ComputeTuning.key("model",1,0,2,882000);
        assertNotEquals(a,ComputeTuning.key("other",1,0,2,882000));
        assertNotEquals(a,ComputeTuning.key("model",2,0,2,882000));
        assertNotEquals(a,ComputeTuning.key("model",1,1,2,882000));
        assertNotEquals(a,ComputeTuning.key("model",1,0,4,882000));
        assertNotEquals(a,ComputeTuning.key("model",1,0,2,60*44100));
        ComputeTuning.Sample s=cpu().record(true,70).begin();
        assertEquals(s.encode(),ComputeTuning.Sample.decode(s.encode()).encode());
        assertEquals(0,ComputeTuning.Sample.decode("2,NaN,0,0,false,false").cpuCount);
        RecoveryPlan p=new RecoveryPlan("audio","content://provider/document/7","model",0,1,2,0,true,false,null,null,null,0,0,false,0,2);
        assertEquals(2,RecoveryPlan.decode(p.encode()).backendMode);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)){out.writeInt(0x53524a32);out.writeUTF("audio");out.writeUTF("content://provider/document/7");out.writeUTF("model");out.writeInt(0);out.writeInt(1);out.writeInt(2);out.writeInt(0);out.writeBoolean(true);out.writeBoolean(true);out.writeInt(0);out.writeInt(0);}
        RecoveryPlan v2=RecoveryPlan.decode(Base64.getEncoder().encodeToString(bytes.toByteArray()));
        assertNotNull(v2);assertEquals(1,v2.backendMode);
    }
    @Test public void thermalCapsOnlyAutomaticThreads(){
        assertEquals(2,CpuProfile.chooseDevice(0,8,6*CpuProfile.GIB,false,false,false,0,2,false));
        assertEquals(1,CpuProfile.chooseDevice(0,8,6*CpuProfile.GIB,false,false,false,0,3,false));
        assertEquals(2,CpuProfile.chooseDevice(0,8,6*CpuProfile.GIB,false,false,false,0,0,true));
        assertEquals(8,CpuProfile.chooseDevice(8,8,6*CpuProfile.GIB,false,false,false,0,3,true));
        assertEquals(1,CpuProfile.chooseDevice(8,8,6*CpuProfile.GIB,false,false,false,1,0,false));
    }
}
