package io.leostrange.uvr;

import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.util.UUID;
import static org.junit.Assert.*;

public class BetaStabilityTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private File wav(File f)throws IOException{try(Wav w=new Wav(f)){w.add(.25f,-.5f);w.add(0,0);}return f;}
    @Test public void headerAndExactLengthRequired()throws Exception{
        File f=wav(temp.newFile());assertTrue(Wav.valid(f,2));assertFalse(Wav.valid(f,1));assertFalse(Wav.valid(f,0));
        try(RandomAccessFile r=new RandomAccessFile(f,"rw")){r.seek(24);r.writeInt(0);}
        assertFalse(Wav.valid(f,2));
    }
    @Test public void placeholderNotCompleted()throws Exception{
        File f=temp.newFile();try(RandomAccessFile r=new RandomAccessFile(f,"rw")){r.setLength(52);}
        assertFalse(Wav.valid(f,2));
    }
    @Test public void historyRejectsCorruptStem()throws Exception{
        File dir=temp.newFolder(UUID.randomUUID().toString());wav(new File(dir,"stem0.wav"));File f=wav(new File(dir,"stem1.wav"));
        ResultHistory.write(dir,"test",new String[]{"V","I"},2,1);assertTrue(ResultHistory.read(dir).complete);
        try(RandomAccessFile r=new RandomAccessFile(f,"rw")){r.seek(40);r.writeInt(0);}
        assertFalse(ResultHistory.read(dir).complete);
        try{ResultHistory.write(dir,"test",new String[]{"V","I"},2,2);fail();}catch(IOException expected){}
    }
    @Test public void referenceRejectsDamagedHeader()throws Exception{
        File dir=temp.newFolder(),f=wav(new File(dir,ReferenceWave.NAME));assertNotNull(ReferenceWave.available(dir,2));
        try(RandomAccessFile r=new RandomAccessFile(f,"rw")){r.seek(0);r.writeInt(0);}
        assertNull(ReferenceWave.available(dir,2));
    }
    @Test public void resamplerKeepsExactOutput()throws Exception{
        ByteArrayOutputStream o=new ByteArrayOutputStream();AudioDecode.Resampler r=new AudioDecode.Resampler(o,44100);
        r.add(0,0);r.add(.5f,-.5f);r.finish();assertEquals(2,r.outputFrames);assertEquals(16,o.size());
    }
    @Test public void frameLimitStopsBeforeWriting()throws Exception{
        ByteArrayOutputStream o=new ByteArrayOutputStream();AudioDecode.Resampler r=new AudioDecode.Resampler(o,44100,()->{},2);
        r.add(0,0);r.add(0,0);try{r.add(0,0);fail();}catch(IOException expected){}
        assertEquals(2,r.outputFrames);assertEquals(16,o.size());
    }
    @Test public void decodeBudgetCheckedImmediatelyAndPeriodically()throws Exception{
        ByteArrayOutputStream o=new ByteArrayOutputStream();int[] calls={0};
        AudioDecode.Resampler r=new AudioDecode.Resampler(o,44100,()->{if(++calls[0]==2)throw new IOException("space");},40000);
        for(int i=0;i<32768;i++)r.add(0,0);
        try{r.add(0,0);fail();}catch(IOException expected){}
        assertEquals(32768,r.outputFrames);assertEquals(2,calls[0]);
    }
    @Test public void invalidPcmAndStallRejected()throws Exception{
        AudioDecode.Resampler r=new AudioDecode.Resampler(new ByteArrayOutputStream(),44100);
        try{r.add(Float.NaN,0);fail();}catch(IOException expected){}
        assertEquals(0,r.outputFrames);assertFalse(AudioDecode.stalled(59_999_999_999L));assertTrue(AudioDecode.stalled(60_000_000_000L));
    }
    @Test public void completedSingleCanRecoverDespiteReportedFailure(){
        for(String s:new String[]{JobLifecycle.QUEUED,JobLifecycle.RUNNING,JobLifecycle.INTERRUPTED,JobLifecycle.FAILED,JobLifecycle.DONE})
            assertTrue(JobLifecycle.canRecoverSingle(s,false,true));
        assertFalse(JobLifecycle.canRecoverSingle(JobLifecycle.CANCELLED,false,true));
        assertFalse(JobLifecycle.canRecoverSingle(JobLifecycle.FAILED,false,false));
        assertFalse(JobLifecycle.canRecoverSingle(JobLifecycle.FAILED,true,true));
    }
    @Test public void fullBatchCheckpointCanRecover(){
        assertTrue(JobLifecycle.canRecoverBatch(JobLifecycle.INTERRUPTED,4,4));
        assertFalse(JobLifecycle.canRecoverBatch(JobLifecycle.CANCELLED,4,4));
        assertFalse(JobLifecycle.canRecoverBatch(JobLifecycle.FAILED,3,4));
        assertFalse(JobLifecycle.canRecoverBatch(JobLifecycle.FAILED,1,1));
    }
    private RecoveryPlan plan(int mode){return new RecoveryPlan("test","content://provider/document/7","selected",mode,1,1,0,false,false,null,null,null,0,0,false);}
    @Test public void pendingTaskProtectsOnlyRequiredModels(){
        String[] kit={"a","b","c"};assertTrue(plan(0).usesModel("selected",kit));assertFalse(plan(0).usesModel("a",kit));
        assertTrue(plan(1).usesModel("b",kit));assertFalse(plan(1).usesModel("selected",kit));assertFalse(plan(3).usesModel("selected",kit));
    }
    @Test public void lowMemoryBlocksDemucsEvenAboveThreshold(){
        assertFalse(ModelRequirements.demucsAvailable(8*CpuProfile.GIB,true));assertFalse(ModelRequirements.splitDemucsAvailable(3*CpuProfile.GIB,true));
        assertTrue(ModelRequirements.splitDemucsAvailable(3*CpuProfile.GIB,false));
    }
}
