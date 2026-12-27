package io.leostrange.uvr;

import org.junit.Test;
import static org.junit.Assert.*;

public class ProcessingTimingTest {
    @Test public void normalHeartbeatIsNotGap(){
        assertFalse(ProcessingTiming.isGap(2010));
        assertEquals(0,ProcessingTiming.sleepMs(2010,2010));
    }
    @Test public void deepSleepIsNotSchedulingDelay(){
        assertTrue(ProcessingTiming.isGap(120000));
        assertEquals(118000,ProcessingTiming.sleepMs(120000,2000));
        assertEquals(0,ProcessingTiming.delayedMs(2000));
    }
    @Test public void runnableDelayIsNotDeepSleep(){
        assertTrue(ProcessingTiming.isGap(120000));
        assertEquals(0,ProcessingTiming.sleepMs(120000,120000));
        assertEquals(118000,ProcessingTiming.delayedMs(120000));
    }
    @Test public void gapsCanBeMixed(){
        assertEquals(60000,ProcessingTiming.sleepMs(120000,60000));
        assertEquals(58000,ProcessingTiming.delayedMs(60000));
    }
    @Test public void clampClockRoundingAndBoundary(){
        assertFalse(ProcessingTiming.isGap(60000));
        assertTrue(ProcessingTiming.isGap(60001));
        assertEquals(0,ProcessingTiming.sleepMs(2000,2001));
        assertEquals(0,ProcessingTiming.delayedMs(1999));
    }
}
