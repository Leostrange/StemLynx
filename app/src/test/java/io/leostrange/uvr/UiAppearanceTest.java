package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;

public class UiAppearanceTest {
    private UiAppearance make(int t,int style,int font,int density,int scale,int text,int accent,int transparency,int corner,boolean animation,boolean dark){return new UiAppearance(t,style,font,density,scale,text,accent,transparency,corner,animation,dark);}
    private UiAppearance standard(int theme,int accent){return make(theme,0,0,0,2,2,accent,0,0,true,true);}
    @Test public void systemThemeFollowsNightMode(){
        assertFalse(make(0,0,0,0,2,2,0,0,0,true,true).light);
        assertTrue(make(0,0,0,0,2,2,0,0,0,true,false).light);
        assertEquals(standard(1,0).bg,make(0,0,0,0,2,2,0,0,0,true,true).bg);
    }
    @Test public void explicitThemesDoNotFollowSystem(){
        for(int t=1;t<UiAppearance.THEMES.length;t++)
            assertEquals(standard(t,0).key(),make(t,0,0,0,2,2,0,0,0,true,false).key());
    }
    @Test public void invalidPreferenceFallsBackToDefault(){
        UiAppearance a=make(-1,99,99,-1,-1,88,99,99,99,true,true);
        assertEquals(standard(1,0).key(),a.key());
    }
    @Test public void controlsStayAtLeast48DpAtAllScales(){
        for(int d=0;d<UiAppearance.DENSITIES.length;d++)
            for(int s=0;s<UiAppearance.SCALES.length;s++)assertTrue(make(1,0,0,d,s,2,0,0,0,true,true).touchDp()>=48);
    }
    @Test public void densityAndTextScaleAreIndependent(){
        UiAppearance a=make(1,0,0,0,0,2,0,0,0,true,true),b=make(1,0,0,2,4,2,0,0,0,true,true);
        assertTrue(a.layout(16)<b.layout(16));assertEquals(a.text(16),b.text(16),0);
        assertEquals(a.layout(16),make(1,0,0,0,0,5,0,0,0,true,true).layout(16),0);
    }
    @Test public void opacityNeverLessThanFourPercentTransparent(){
        for(int i=0;i<UiAppearance.TRANSPARENCIES.length;i++){
            UiAppearance a=make(1,0,0,0,2,2,0,i,0,true,true);
            assertEquals(255-Math.round(255*(4+2*i)/100f),a.popup()>>>24);
            assertEquals(a.field&0xffffff,a.popup()&0xffffff);
        }
    }
    @Test public void individualCornerSettingOverridesStyle(){
        assertEquals(make(1,0,0,0,2,2,0,0,2,true,true).corner(16),make(1,2,0,0,2,2,0,0,2,true,true).corner(16));
        assertTrue(make(1,0,0,0,2,2,0,0,1,true,true).corner(16)<make(1,0,0,0,2,2,0,0,3,true,true).corner(16));
    }
    private double lum(int c){double[] f={(c>>16&255)/255d,(c>>8&255)/255d,(c&255)/255d};for(int i=0;i<3;i++)f[i]=f[i]<=.04045?f[i]/12.92:Math.pow((f[i]+.055)/1.055,2.4);return .2126*f[0]+.7152*f[1]+.0722*f[2];}
    private double contrast(int a,int b){double x=lum(a),y=lum(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    @Test public void paletteContrastForTextAndPrimaryButtons(){
        for(int t=1;t<UiAppearance.THEMES.length;t++)for(int ac=0;ac<UiAppearance.ACCENTS.length;ac++){
            UiAppearance a=standard(t,ac);
            assertTrue("text theme "+t,contrast(a.fg,a.panel)>=4.5);
            assertTrue("muted theme "+t,contrast(a.muted,a.panel)>=4.5);
            assertTrue("primary theme "+t+" accent "+ac,contrast(a.onAccent,a.accent)>=4.5);
            assertTrue("selected theme "+t+" accent "+ac,contrast(a.fg,a.selected())>=4.5);
        }
    }
    @Test public void dropdownOpensAboveWithGapRatherThanOverlappingField(){
        assertEquals(6,MenuGeometry.anchoredOffset(200,150,6,48));
        assertEquals(-204,MenuGeometry.anchoredOffset(100,150,6,48));
        assertEquals(150,MenuGeometry.limitHeight(360,100,150,240));
    }
}
