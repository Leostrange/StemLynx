package io.leostrange.uvr;

import org.junit.Test;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;

public class BackendPolicyTest {
    @Test public void restrictToSupportedMdx(){
        assertFalse(BackendPolicy.useXnnpack(false,false,true));
        assertFalse(BackendPolicy.useXnnpack(true,true,true));
        assertFalse(BackendPolicy.useXnnpack(true,false,false));
        assertTrue(BackendPolicy.useXnnpack(true,false,true));
    }
    @Test public void retryOnceOnProviderFailure()throws Exception{
        List<Boolean> calls=new ArrayList<>();int[] fallback={0};
        BackendPolicy.run(true,new AtomicBoolean(),x->{calls.add(x);if(x)throw new UnsatisfiedLinkError("provider");},()->fallback[0]++);
        assertEquals(Arrays.asList(true,false),calls);assertEquals(1,fallback[0]);
    }
    @Test public void noRetryOnSuccessfulAttempt()throws Exception{
        List<Boolean> calls=new ArrayList<>();
        BackendPolicy.run(true,new AtomicBoolean(),calls::add,()->fail("retry"));
        assertEquals(Collections.singletonList(true),calls);
    }
    @Test public void noRetryOnDiskFailure()throws Exception{
        try{BackendPolicy.run(true,new AtomicBoolean(),x->{throw new IOException("disk");},()->fail("retry"));fail("expected exception");}
        catch(IOException e){assertEquals("disk",e.getMessage());}
    }
    @Test public void noRetryAfterCancellation()throws Exception{
        AtomicBoolean stop=new AtomicBoolean();
        try{BackendPolicy.run(true,stop,x->{stop.set(true);throw new UnsatisfiedLinkError("provider");},()->fail("retry"));fail("expected cancellation");}
        catch(InterruptedIOException expected){}
    }
    @Test public void noRetryOnCpuOrSecondFailure()throws Exception{
        for(boolean initial:new boolean[]{false,true}){
            List<Boolean> calls=new ArrayList<>();
            try{BackendPolicy.run(initial,new AtomicBoolean(),x->{calls.add(x);throw new UnsatisfiedLinkError("provider");},()->{});fail("expected failure");}
            catch(UnsatisfiedLinkError expected){}
            assertEquals(initial?Arrays.asList(true,false):Collections.singletonList(false),calls);
        }
    }
    @Test public void noRetryOnMemoryExhaustion()throws Exception{
        try{BackendPolicy.run(true,new AtomicBoolean(),x->{throw new OutOfMemoryError("memory");},()->fail("retry"));fail("expected failure");}
        catch(OutOfMemoryError expected){}
    }
}
