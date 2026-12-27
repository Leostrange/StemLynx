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
    @Test public void actualSlowLogDoesNotPoisonEta(){
        ProcessingTiming.Eta eta=new ProcessingTiming.Eta();
        long[][] fragments={{168726,156691,126601,1},{68787,68787,123194,0},
            {437925,244144,122576,1},{68693,68693,120556,0},{71115,71115,121328,0},
            {68795,68795,119332,0},{65027,65027,116844,0},{67769,67769,118126,0},
            {78694,78694,134093,0},{66227,66227,118927,0},{71601,71601,128691,0},
            {81206,81206,144899,0},{90676,90676,150820,0},{92159,92159,158142,0},
            {1017112,1017112,151825,1},{2143361,2143361,187841,1},
            {106986,106986,180997,0},{4714154,4714154,169459,1}};
        for(long[] f:fragments)eta.record(f[0],ProcessingTiming.usableFragment(f[0],f[1],f[2],f[3]!=0));
        assertEquals(4466,eta.remainingSeconds(55));
        assertFalse(ProcessingTiming.usableFragment(4714154,4714154,169459,false));
    }
    @Test public void etaNeedsTwoUsableSamples(){
        ProcessingTiming.Eta eta=new ProcessingTiming.Eta();
        eta.record(900000,false);eta.record(60000,true);
        assertEquals(-1,eta.remainingSeconds(10));
        eta.record(80000,true);assertEquals(700,eta.remainingSeconds(10));
        assertEquals(0,eta.remainingSeconds(0));
    }
}
