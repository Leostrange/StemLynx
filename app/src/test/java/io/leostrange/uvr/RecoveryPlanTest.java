package io.leostrange.uvr;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.io.InterruptedIOException;

public class RecoveryPlanTest {
    private static RecoveryPlan single(){return new RecoveryPlan("Песня.wav","content://provider/document/7","model-id",3,2,0,1,true,false,null,null,null,0,0,false);}
    private static RecoveryPlan batch(){return new RecoveryPlan("Очередь","content://provider/tree/output","model-id",0,1,4,2,false,true,
            new String[]{"content://provider/document/1","content://provider/document/2","content://provider/document/3"},new String[]{"a.wav","b.wav","c.wav"},new int[]{1,0,1},3,2,true);}
    @Test public void singleRoundTripFreezesSettings(){
        RecoveryPlan p=RecoveryPlan.decode(single().encode());assertNotNull(p);assertFalse(p.batch());assertEquals(1,p.total());assertEquals("Песня.wav",p.source);assertEquals("content://provider/document/7",p.data);
        assertEquals(3,p.mode);assertEquals(2,p.quality);assertEquals(0,p.threads);assertEquals(1,p.cleanup);assertTrue(p.reference);assertFalse(p.xnnpack);assertEquals("model-id",p.model);
    }
    @Test public void batchRoundTripPreservesOrderAndOwnedGrants(){
        RecoveryPlan p=RecoveryPlan.decode(batch().encode());assertNotNull(p);assertTrue(p.batch());assertEquals(3,p.total());assertArrayEquals(batch().inputs,p.inputs);assertArrayEquals(batch().names,p.names);assertArrayEquals(new int[]{1,0,1},p.acquired);assertEquals(3,p.treeGrant);assertEquals(2,p.format);assertTrue(p.history);assertTrue(p.xnnpack);
    }
    @Test public void malformedRecordAndTrailingBytesRejected(){
        assertNull(RecoveryPlan.decode("oops!"));assertNull(RecoveryPlan.decode(null));byte[] raw=Base64.getDecoder().decode(single().encode());
        assertNull(RecoveryPlan.decode(Base64.getEncoder().encodeToString(Arrays.copyOf(raw,raw.length-1))));
        assertNull(RecoveryPlan.decode(Base64.getEncoder().encodeToString(Arrays.copyOf(raw,raw.length+1))));
    }
    @Test public void invalidQueueAndNonContentSourceRejected(){
        try{new RecoveryPlan("a","https://example.com/a","model-id",0,1,1,0,false,false,null,null,null,0,0,false);fail();}catch(IllegalArgumentException expected){}
        try{new RecoveryPlan("a","content://provider/tree/a","model-id",0,1,1,0,false,false,new String[]{"content://provider/doc/a"},new String[]{"a"},new int[]{0},3,0,false);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void checkpointIsStrictlySequential(){
        assertEquals(1,RecoveryPlan.checkpoint(0,1,3));assertEquals(3,RecoveryPlan.checkpoint(2,3,3));
        for(int next:new int[]{0,1,3,4})try{RecoveryPlan.checkpoint(1,next,3);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void resumeSkipsCompletedItems()throws Exception{
        List<Integer> items=new ArrayList<>(),completed=new ArrayList<>();BatchPlan.executeFrom(4,2,new AtomicBoolean(),items::add,completed::add);
        assertEquals(Arrays.asList(2,3),items);assertEquals(Arrays.asList(3,4),completed);
        items.clear();BatchPlan.executeFrom(4,4,new AtomicBoolean(),items::add,completed::add);assertTrue(items.isEmpty());
    }
    @Test public void failureDoesNotConfirmCurrentItem()throws Exception{
        List<Integer> completed=new ArrayList<>();try{BatchPlan.executeFrom(4,1,new AtomicBoolean(),i->{if(i==2)throw new InterruptedIOException("failure");},completed::add);fail();}catch(InterruptedIOException expected){}
        assertEquals(Collections.singletonList(2),completed);
    }
    @Test public void memoryPressureChangesAutoNotManual(){
        assertEquals(1,CpuProfile.choose(0,8,6*CpuProfile.GIB,false,true));assertEquals(4,CpuProfile.choose(0,8,6*CpuProfile.GIB,false,false));
        assertEquals(8,CpuProfile.choose(8,8,6*CpuProfile.GIB,false,true));assertEquals(4,CpuProfile.choose(8,8,6*CpuProfile.GIB,true,true));
    }
    @Test public void interruptedStateCanRetryButNotFinishAgain(){
        assertTrue(JobLifecycle.retryable(JobLifecycle.INTERRUPTED));assertTrue(JobLifecycle.retryable(JobLifecycle.FAILED));assertFalse(JobLifecycle.retryable(JobLifecycle.CANCELLED));assertFalse(JobLifecycle.active(JobLifecycle.INTERRUPTED));assertFalse(JobLifecycle.canFinish(JobLifecycle.INTERRUPTED,"x","x"));
    }
}
