package io.leostrange.uvr;

import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

public class ResultHistoryTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private File make(String id,int count,long frames)throws Exception{
        File dir=temp.newFolder(id);
        for(int i=0;i<count;i++)try(RandomAccessFile f=new RandomAccessFile(new File(dir,"stem"+i+".wav"),"rw")){Wav.header(f,frames*4);f.setLength(44+frames*4);}
        return dir;
    }
    private static String id(){return UUID.randomUUID().toString();}
    @Test public void metadataRoundTrip()throws Exception{
        File dir=make(id(),2,44100);String[] stems={"Vocals","Instrumental"};ResultHistory.write(dir,"Мой трек.wav",stems,44100,123);
        ResultHistory.Entry e=ResultHistory.read(dir);assertNotNull(e);assertEquals(dir.getName(),e.id);assertEquals("Мой трек.wav",e.source);assertArrayEquals(stems,e.stems);assertEquals(44100,e.frames);assertEquals(123,e.created);assertTrue(e.complete);assertEquals(2*(44+44100*4),e.bytes());
        assertFalse(new File(dir,"result.meta.tmp").exists());assertEquals(2,e.files(temp.getRoot()).length);
    }
    @Test public void sortAndIgnoreUncommitted()throws Exception{
        File a=make(id(),2,1),b=make(id(),4,1);make(id(),2,1);
        ResultHistory.write(a,"a",new String[]{"V","I"},1,10);ResultHistory.write(b,"b",new String[]{"V","B","D","O"},1,20);
        List<ResultHistory.Entry> list=ResultHistory.list(temp.getRoot());assertEquals(2,list.size());assertEquals(b.getName(),list.get(0).id);assertEquals(a.getName(),list.get(1).id);
    }
    @Test public void missingFileMarksIncomplete()throws Exception{
        File dir=make(id(),2,3);ResultHistory.write(dir,"a",new String[]{"V","I"},3,1);assertTrue(new File(dir,"stem1.wav").delete());assertFalse(ResultHistory.read(dir).complete);
    }
    @Test public void refuseIncompleteWrite()throws Exception{
        File dir=make(id(),2,3);try{ResultHistory.write(dir,"a",new String[]{"V","I"},4,1);fail();}catch(IOException expected){}assertNull(ResultHistory.read(dir));
    }
    @Test public void malformedMetadataIgnored()throws Exception{
        File dir=make(id(),2,1);try(FileOutputStream out=new FileOutputStream(new File(dir,ResultHistory.METADATA))){out.write(new byte[]{1,2,3});}assertNull(ResultHistory.read(dir));
    }
    @Test public void archiveDirectoryRenameKeepsMetadata()throws Exception{
        File dir=make(id(),4,2);ResultHistory.write(dir,"a",new String[]{"V","B","D","O"},2,1);File dest=new File(temp.getRoot(),id());assertTrue(dir.renameTo(dest));
        ResultHistory.Entry e=ResultHistory.read(dest);assertEquals(dest.getName(),e.id);assertTrue(e.complete);assertEquals(4,e.files(temp.getRoot()).length);
    }
    @Test public void deletionPreservesOtherResultsAndCountsBytes()throws Exception{
        File a=make(id(),2,1),b=make(id(),2,2);
        ResultHistory.write(a,"a",new String[]{"V","I"},1,1);ResultHistory.write(b,"b",new String[]{"V","I"},2,2);
        long removed=ResultHistory.usedBytes(temp.getRoot());assertTrue(ResultHistory.delete(a));assertFalse(a.exists());assertTrue(ResultHistory.read(b).complete);assertTrue(ResultHistory.usedBytes(temp.getRoot())<removed);
        assertFalse(ResultHistory.delete(temp.getRoot()));assertTrue(b.exists());
    }
    @Test public void validatesFrameBoundsAndIds(){
        assertFalse(ResultHistory.validFrames(0));assertFalse(ResultHistory.validFrames(Long.MAX_VALUE));assertTrue(ResultHistory.validFrames(44100));assertFalse(ResultHistory.validId("../x"));assertTrue(ResultHistory.validId(id()));
    }
}
