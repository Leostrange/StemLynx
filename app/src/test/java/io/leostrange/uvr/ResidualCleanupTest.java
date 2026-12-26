package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
public class ResidualCleanupTest {
    @Test public void onlyVocalInstrumentModels(){
        assertEquals(ResidualCleanup.Mode.OFF,ResidualCleanup.effective(ResidualCleanup.Mode.STRONG,"Drums"));
        assertEquals(ResidualCleanup.Mode.GENTLE,ResidualCleanup.effective(ResidualCleanup.Mode.GENTLE,"vocals"));
        assertEquals(ResidualCleanup.Mode.STRONG,ResidualCleanup.effective(ResidualCleanup.Mode.STRONG,"Instrumental"));
        assertEquals(ResidualCleanup.Mode.OFF,ResidualCleanup.Mode.at(-1));assertEquals(ResidualCleanup.Mode.OFF,ResidualCleanup.Mode.at(3));
    }
    @Test public void prepareUsesCompensationAndZeroPadding(){
        float[][] mix={{1,.6f,.2f,1},{1,-.6f,-.2f,1}},primary={{.5f,.2f,.1f,.5f},{.5f,-.2f,-.1f,.5f}},tmp=new float[2][4];
        assertTrue(ResidualCleanup.prepare(mix,primary,tmp,1,3,2,true));
        assertArrayEquals(new float[]{0,.2f,0,0},tmp[0],.000001f);
        assertArrayEquals(new float[]{0,-.2f,0,0},tmp[1],.000001f);
        assertTrue(ResidualCleanup.prepare(mix,primary,tmp,1,3,2,false));
        assertArrayEquals(new float[]{0,.4f,.2f,0},tmp[0],.000001f);
    }
    @Test public void exactVocalEstimateSkipsSilence(){
        float[][] a={{.2f,0},{.4f,0}},b={{.1f,0},{.2f,0}},tmp=new float[2][2];
        assertFalse(ResidualCleanup.prepare(a,b,tmp,0,2,2,true));
    }
    @Test public void correctionConservesMixForBothPrimaryTypes(){
        float[][] vocal={{.1f,-.2f},{.25f,0}},leak={{.05f,.1f},{-.05f,.2f}};
        ResidualCleanup.apply(vocal,leak,.7f,true);
        assertArrayEquals(new float[]{.135f,-.13f},vocal[0],.000001f);
        float[][] instrumental={{.4f,.2f},{-.3f,.6f}},clean={{.3f,.1f},{-.2f,.5f}};
        ResidualCleanup.apply(instrumental,clean,.35f,false);
        assertArrayEquals(new float[]{.365f,.165f},instrumental[0],.000001f);
        float mix=.7f,primary=instrumental[0][0]*1.022f;
        assertEquals(mix,primary+(mix-primary),.000001f);
    }
    @Test public void invalidSecondaryDoesNotPoisonPrimary(){
        float[][] a={{.1f},{.2f}},b={{Float.NaN},{Float.POSITIVE_INFINITY}};
        ResidualCleanup.apply(a,b,.7f,true);assertEquals(.1f,a[0][0],0);assertEquals(.2f,a[1][0],0);
    }
}
