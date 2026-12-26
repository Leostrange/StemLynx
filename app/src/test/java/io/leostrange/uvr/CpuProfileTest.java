package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
public class CpuProfileTest {
    @Test public void automaticMemoryBands(){
        assertEquals(2,CpuProfile.choose(0,8,(long)(2.7*CpuProfile.GIB),false));
        assertEquals(2,CpuProfile.choose(0,8,(long)(3.4*CpuProfile.GIB),false));
        assertEquals(1,CpuProfile.choose(0,8,CpuProfile.GIB,false));
        assertEquals(4,CpuProfile.choose(0,8,5*CpuProfile.GIB,false));
    }
    @Test public void manualAndCoreLimits(){
        assertEquals(6,CpuProfile.choose(6,8,2*CpuProfile.GIB,false));
        assertEquals(2,CpuProfile.choose(8,2,5*CpuProfile.GIB,false));
        assertEquals(4,CpuProfile.choose(8,8,5*CpuProfile.GIB,true));
        assertEquals(1,CpuProfile.choose(0,0,0,false));
    }
}
