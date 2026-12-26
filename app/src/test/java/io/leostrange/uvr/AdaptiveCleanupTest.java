package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
import java.io.*;
import java.util.Base64;

public class AdaptiveCleanupTest {
    static float[][] stereo(int n,float l,float r){float[][] b=new float[2][n];Arrays.fill(b[0],l);Arrays.fill(b[1],r);return b;}
    @Test public void alignedLeakIsReducedWithoutAlteringPadding(){
        int n=2000;float[][] mix=stereo(n,.6f,-.5f),p=stereo(n,.2f,-.1f),leak=stereo(n,.1f,-.1f);
        ResidualCleanup.applyAdaptive(mix,p,leak,10,n-10,1,true);
        assertEquals(.2f,p[0][0],0);assertEquals(.2f,p[0][n-1],0);assertTrue(p[0][1500]>.24f);assertTrue(p[1][1500]<-.14f);
    }
    @Test public void rejectsOppositePhaseAndLimitsExtremePrediction(){
        float[][] mix=stereo(1764,.5f,-.5f),p=stereo(1764,.2f,-.2f),secondary=stereo(1764,-.4f,.4f);
        ResidualCleanup.applyAdaptive(mix,p,secondary,0,1764,1,true);assertEquals(.2f,p[0][1000],0);
        secondary=stereo(1764,10,-10);ResidualCleanup.applyAdaptive(mix,p,secondary,0,1764,1,true);
        assertTrue(p[0][1500]>.2f);assertTrue(p[0][1500]<=.2+.55*.6*.3+1e-5);
    }
    @Test public void instrumentalModeAndNonfinite(){
        float[][] mix=stereo(1764,.5f,-.6f),p=stereo(1764,.4f,-.45f),clean=stereo(1764,.3f,-.35f);clean[0][100]=Float.NaN;
        ResidualCleanup.applyAdaptive(mix,p,clean,0,1764,1,false);assertEquals(.4f,p[0][100],0);assertTrue(p[0][1500]<.36f);assertTrue(p[1][1500]>-.41f);
    }
    @Test public void resourcePolicyPreservesManualUnlessEconomy(){
        assertEquals(1,CpuProfile.chooseResource(0,8,3*CpuProfile.GIB,true,true,false,0));
        assertEquals(2,CpuProfile.chooseResource(0,8,3*CpuProfile.GIB,false,false,false,0));
        assertEquals(4,CpuProfile.chooseResource(4,8,3*CpuProfile.GIB,true,true,false,0));
        assertEquals(1,CpuProfile.chooseResource(8,8,6*CpuProfile.GIB,false,false,false,1));
    }
    @Test public void journalResourceAndAdaptiveModeRoundTripAndLegacy()throws Exception{
        RecoveryPlan p=new RecoveryPlan("audio","content://provider/document/7","model",0,2,4,3,true,false,null,null,null,0,0,false,1);
        RecoveryPlan got=RecoveryPlan.decode(p.encode());assertEquals(3,got.cleanup);assertEquals(1,got.resource);assertEquals(ResidualCleanup.Mode.ADAPTIVE,ResidualCleanup.Mode.at(3));
        ByteArrayOutputStream data=new ByteArrayOutputStream();try(DataOutputStream out=new DataOutputStream(data)){out.writeInt(0x53524a31);out.writeUTF("audio");out.writeUTF("content://provider/document/7");out.writeUTF("model");out.writeInt(0);out.writeInt(1);out.writeInt(2);out.writeInt(2);out.writeBoolean(true);out.writeBoolean(false);out.writeInt(0);}
        got=RecoveryPlan.decode(Base64.getEncoder().encodeToString(data.toByteArray()));assertNotNull(got);assertEquals(0,got.resource);assertEquals(2,got.cleanup);
    }
}
