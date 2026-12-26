package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
public class MixExportStateTest {
    @Test public void locksSourceUntilOwnerFinishes(){
        MixExportState s=new MixExportState();String first=s.begin("job1");
        assertNotNull(first);assertNull(s.begin("job2"));assertTrue(s.snapshot().busy);
        s.update(first,47);s.update(first,10);assertEquals(47,s.snapshot().progress);
        assertFalse(s.cancel("stale"));assertTrue(s.cancel(first));assertTrue(s.snapshot().cancelling);assertTrue(s.snapshot().busy);
        assertFalse(s.finish("stale",true,"done"));assertTrue(s.finish(first,false,"cancelled"));assertFalse(s.snapshot().busy);
        String second=s.begin("job2");assertNotNull(second);assertNotEquals(first,second);assertFalse(s.cancel(first));
        assertTrue(s.finish(second,true,"done"));assertEquals(100,s.snapshot().progress);
    }
}
