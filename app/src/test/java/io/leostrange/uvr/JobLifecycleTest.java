package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
public class JobLifecycleTest {
    @Test public void activeJobStates(){
        assertTrue(JobLifecycle.active(JobLifecycle.QUEUED));assertTrue(JobLifecycle.active(JobLifecycle.RUNNING));
        for(String s:new String[]{JobLifecycle.IDLE,JobLifecycle.DONE,JobLifecycle.FAILED,JobLifecycle.CANCELLED})assertFalse(JobLifecycle.active(s));
    }
    @Test public void sameJobMayFinishOnce(){
        assertTrue(JobLifecycle.canFinish(JobLifecycle.RUNNING,"job-1","job-1"));
        assertTrue(JobLifecycle.canFinish(JobLifecycle.QUEUED,"job-1","job-1"));
        assertFalse(JobLifecycle.canFinish(JobLifecycle.DONE,"job-1","job-1"));
        assertFalse(JobLifecycle.canFinish(JobLifecycle.RUNNING,"old","new"));
    }
    @Test public void activityRecreationDoesNotInterruptRunningService(){
        assertFalse(JobLifecycle.orphaned(JobLifecycle.RUNNING,"job-1","job-1",1000000));
        assertFalse(JobLifecycle.orphaned(JobLifecycle.QUEUED,"job-1",null,1000));
    }
    @Test public void systemLossCannotLookLikeSuccessfulJob(){
        assertTrue(JobLifecycle.orphaned(JobLifecycle.RUNNING,"job-1",null,100));
        assertTrue(JobLifecycle.orphaned(JobLifecycle.QUEUED,"job-1",null,21000));
        assertFalse(JobLifecycle.orphaned(JobLifecycle.DONE,"job-1",null,10000000));
    }
}
