package io.leostrange.uvr;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;

public class ReferenceWaveTest{
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private File pcm()throws Exception{
        File f=temp.newFile();try(DataOutputStream out=new DataOutputStream(new FileOutputStream(f))){for(float x:new float[]{.25f,-.5f,1,-1})out.writeInt(Integer.reverseBytes(Float.floatToIntBits(x)));}return f;
    }
    @Test public void exactAlignedPcm16()throws Exception{
        File dir=temp.newFolder(),target=new File(dir,ReferenceWave.NAME);ReferenceWave.write(pcm(),target,2,new AtomicBoolean());assertNotNull(ReferenceWave.available(dir,2));
        try(RandomAccessFile f=new RandomAccessFile(target,"r")){f.seek(44);for(int sample:new int[]{8192,-16384,32767,-32768})assertEquals(sample,Short.reverseBytes(f.readShort()));}
        assertNull(ReferenceWave.available(dir,3));
    }
    @Test public void cancellationDeletesPartial()throws Exception{
        File target=new File(temp.newFolder(),ReferenceWave.NAME);
        try{ReferenceWave.write(pcm(),target,2,new AtomicBoolean(true));fail();}catch(InterruptedIOException expected){}
        assertFalse(target.exists());
    }
    @Test public void incorrectLengthRejected()throws Exception{
        File target=new File(temp.newFolder(),ReferenceWave.NAME);
        try{ReferenceWave.write(pcm(),target,3,new AtomicBoolean());fail();}catch(IOException expected){}
        assertFalse(target.exists());
    }
}
