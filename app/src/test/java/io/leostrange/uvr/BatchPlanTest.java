package io.leostrange.uvr;
import org.junit.Test;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;

public class BatchPlanTest {
    @Test public void followsOrderAndCountsOnlySuccess()throws Exception{
        List<Integer> order=new ArrayList<>(),completed=new ArrayList<>();
        BatchPlan.execute(3,new AtomicBoolean(),order::add,completed::add);
        assertEquals(Arrays.asList(0,1,2),order);assertEquals(Arrays.asList(1,2,3),completed);
    }
    @Test public void stopsAfterError()throws Exception{
        List<Integer> completed=new ArrayList<>();
        try{BatchPlan.execute(3,new AtomicBoolean(),i->{if(i==1)throw new IOException("disk");},completed::add);fail();}
        catch(IOException expected){assertEquals("disk",expected.getMessage());}
        assertEquals(Collections.singletonList(1),completed);
    }
    @Test public void stopsBetweenFiles()throws Exception{
        AtomicBoolean stop=new AtomicBoolean();List<Integer> completed=new ArrayList<>();
        try{BatchPlan.execute(3,stop,i->{assertEquals(0,i);stop.set(true);},completed::add);fail();}
        catch(InterruptedIOException expected){}
        assertEquals(Collections.singletonList(1),completed);
    }
    @Test public void rejectsInvalidSizes()throws Exception{
        for(int n:new int[]{0,1,21})try{BatchPlan.execute(n,new AtomicBoolean(),i->fail(),i->fail());fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void progressWeightsAndBoundaries(){
        assertEquals(0,BatchPlan.progress(0,2,0,0));assertEquals(45,BatchPlan.progress(0,2,100,0));assertEquals(50,BatchPlan.progress(0,2,100,100));assertEquals(100,BatchPlan.progress(1,2,100,100));
    }
    @Test public void folderNamesSafeAndDistinct(){
        String id="abcdef12-0000-0000-0000-000000000000";
        assertEquals("01_Мой трек_abcdef12",BatchPlan.folderName("Мой трек.wav",0,id));
        assertNotEquals(BatchPlan.folderName("same.wav",0,id),BatchPlan.folderName("same.wav",1,id));
        assertFalse(BatchPlan.folderName("../x/y.wav",0,id).contains("/"));
    }
    @Test public void demucsThreadMapping(){
        assertEquals(2,CpuProfile.displayedThreadIndex(4,true));
        assertEquals(3,CpuProfile.displayedThreadIndex(5,true));
        assertEquals(5,CpuProfile.savedThreadIndex(3,true));
        assertEquals(4,CpuProfile.displayedThreadIndex(4,false));
    }
}
