package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;

public class AdaptiveTransitionTest {
    private static final int B=882;
    private static float[][] stereo(int n,float l,float r){return AdaptiveCleanupTest.stereo(n,l,r);}
    @Test public void confidenceDropHasNoBoundaryStep(){
        float[][] mix=stereo(3*B,.6f,.6f),primary=stereo(3*B,.2f,.2f),secondary=stereo(3*B,.1f,.1f);
        for(int c=0;c<2;c++)for(int i=B;i<2*B;i++)secondary[c][i]=-.1f;
        ResidualCleanup.applyAdaptive(mix,primary,secondary,0,3*B,1,true);
        assertEquals(.255f,primary[0][0],1e-6f);
        assertEquals(.2f,primary[0][B-1],1e-7f);
        assertEquals(primary[0][B-1],primary[0][B],0);
        assertEquals(primary[0][2*B-1],primary[0][2*B],0);
        assertEquals(.255f,primary[0][3*B-1],1e-6f);
        for(int i=1;i<3*B;i++)assertTrue(Math.abs(primary[0][i]-primary[0][i-1])<.0002);
    }
    @Test public void quietAlignedLeakIsStillCorrectedAndShortTailMatches(){
        float[][] m=stereo(B+1,4e-6f,-4e-6f),p=stereo(B+1,1e-6f,-1e-6f),s=stereo(B+1,1e-6f,-1e-6f);
        ResidualCleanup.applyAdaptive(m,p,s,0,B+1,1,true);
        assertEquals(1.55e-6f,p[0][0],1e-10f);
        assertEquals(p[0][B-1],p[0][B],1e-10f);
        assertEquals(-p[0][B],p[1][B],0);
    }
    @Test public void silenceAndPaddingAreNotChanged(){
        float[][] m=stereo(B+2,0,0),p=stereo(B+2,0,0),s=stereo(B+2,1,-1);
        p[0][0]=.2f;p[0][B+1]=-.2f;
        ResidualCleanup.applyAdaptive(m,p,s,1,B+1,1,true);
        assertEquals(.2f,p[0][0],0);assertEquals(-.2f,p[0][B+1],0);
        for(int i=1;i<=B;i++){assertEquals(0,p[0][i],0);assertEquals(0,p[1][i],0);}
    }
    @Test public void peakProtectionUsesSameGainForBothChannels(){
        float[][] m=stereo(B,1,.5f),p=stereo(B,0,0),s=stereo(B,.2f,.1f);
        s[0][B/2]=20;s[1][B/2]=10;
        ResidualCleanup.applyAdaptive(m,p,s,0,B,1,true);
        assertTrue(p[0][B/2]<=3*Math.sqrt(.625)+1e-6);
        for(int i=0;i<B;i++){assertEquals(p[0][i]/2,p[1][i],1e-7f);assertEquals(p[0][0]/.2,p[0][i]/s[0][i],1e-6);}
    }
    @Test public void invalidStereoPairAndInvalidCompensationAreIgnored(){
        float[][] m=stereo(B,1,1),p=stereo(B,.2f,.2f),s=stereo(B,.1f,.1f);
        s[0][10]=Float.NaN;
        ResidualCleanup.applyAdaptive(m,p,s,0,B,0,true);assertEquals(.2f,p[0][0],0);
        ResidualCleanup.applyAdaptive(m,p,s,0,B,1,true);
        assertEquals(.2f,p[0][10],0);assertEquals(.2f,p[1][10],0);
        assertTrue(p[0][11]>.2f);
    }
    @Test public void syntheticLeakReducedWithoutChangingOrthogonalBackground(){
        int n=4*B;float[][] mix=new float[2][n],primary=new float[2][n],secondary=new float[2][n];
        double leakBefore=0,leakAfter=0,backgroundError=0;
        for(int i=0;i<n;i++)for(int c=0;c<2;c++){
            float v=(float)(.02*Math.sin(2*Math.PI*200*i/44100));
            float bg=(float)(.05*Math.cos(2*Math.PI*500*i/44100))*(c==0?1:-1);
            primary[c][i]=v;secondary[c][i]=v;mix[c][i]=bg+2*v;
        }
        ResidualCleanup.applyAdaptive(mix,primary,secondary,0,n,1,true);
        for(int i=0;i<n;i++){
            double v=secondary[0][i],l=mix[0][i]-primary[0][i],r=mix[1][i]-primary[1][i];
            double bg=(mix[0][i]-mix[1][i])/2;
            leakBefore+=v*v;leakAfter+=((l+r)/2)*((l+r)/2);
            backgroundError+=Math.pow((l-r)/2-bg,2);
        }
        assertTrue(leakAfter/leakBefore<.25);assertTrue(backgroundError<1e-12);
    }
}
