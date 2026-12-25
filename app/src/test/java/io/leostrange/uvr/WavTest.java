package io.leostrange.uvr;
import org.junit.Test;
import java.io.*;
import static org.junit.Assert.*;
public class WavTest {
    @Test public void headerAndClipping()throws Exception{
        File f=File.createTempFile("wavtest",".wav");
        try{
            try(Wav writer=new Wav(f)){writer.add(1.2f,-1.2f);writer.add(.5f,0);}
            try(RandomAccessFile r=new RandomAccessFile(f,"r")){
                assertEquals(52,r.length()); assertEquals(0x52494646,r.readInt());
                assertEquals(44,Integer.reverseBytes(r.readInt()));
                r.seek(40);assertEquals(8,Integer.reverseBytes(r.readInt()));
                assertEquals(32767,Short.reverseBytes(r.readShort()));assertEquals(-32768,Short.reverseBytes(r.readShort()));
            }
        }finally{f.delete();}
    }
}
