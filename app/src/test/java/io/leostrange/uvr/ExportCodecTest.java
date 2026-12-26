package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class ExportCodecTest {
    private static File track(int frames)throws IOException{File f=File.createTempFile("codec-",".wav");try(Wav w=new Wav(f)){for(int i=0;i<frames;i++)w.add((float)(.2*Math.sin(i*.15)),(float)(.3*Math.cos(i*.21)));}return f;}
    @Test public void validFormatDefaultsAndExtensions(){
        assertEquals(ExportFormat.WAV,ExportFormat.at(-1));assertEquals(ExportFormat.WAV,ExportFormat.at(99));
        assertEquals("flac",ExportFormat.FLAC.extension);assertEquals("audio/mpeg",ExportFormat.MP3_320.mime);assertEquals(320,ExportFormat.MP3_320.bitrate);
    }
    @Test public void singleStemWavUnchanged()throws Exception{
        File f=track(17);try{ByteArrayOutputStream o=new ByteArrayOutputStream();ExportCodec.encode(new File[]{f},17,new float[]{1},o,ExportFormat.WAV,new AtomicBoolean(),p->{});assertArrayEquals(java.nio.file.Files.readAllBytes(f.toPath()),o.toByteArray());}finally{f.delete();}
    }
    @Test public void flacHeaderAndCrc()throws Exception{
        File f=track(4096);try{ByteArrayOutputStream o=new ByteArrayOutputStream();ExportCodec.encode(new File[]{f},4096,new float[]{1},o,ExportFormat.FLAC,new AtomicBoolean(),p->{});byte[] b=o.toByteArray();
            assertEquals("fLaC",new String(b,0,4,java.nio.charset.StandardCharsets.US_ASCII));assertEquals(0x80000022,ByteBuffer.wrap(b).getInt(4));
            long fields=ByteBuffer.wrap(b).getLong(18);assertEquals(44100,fields>>>44);assertEquals(4096,fields&0xfffffffffL);
            assertEquals(255,b[42]&255);assertEquals(0xf8,b[43]&255);assertEquals(0,FlacWriter.crc8(java.util.Arrays.copyOfRange(b,42,50),8));
            assertEquals(0,FlacWriter.crc16(java.util.Arrays.copyOfRange(b,42,b.length),b.length-42));assertTrue(b.length<f.length());
        }finally{f.delete();}
    }
    @Test public void mp3BothBitratesProduceMpegFrames()throws Exception{
        File f=track(8192);try{
            for(ExportFormat format:new ExportFormat[]{ExportFormat.MP3_192,ExportFormat.MP3_320}){
                ByteArrayOutputStream o=new ByteArrayOutputStream();ExportCodec.encode(new File[]{f},8192,new float[]{1},o,format,new AtomicBoolean(),p->{});byte[] b=o.toByteArray();
                assertTrue(b.length>100);assertEquals(255,b[0]&255);assertEquals(0xe0,b[1]&0xe0);assertEquals(format==ExportFormat.MP3_192?11:14,(b[2]>>>4)&15);assertEquals(0,(b[2]>>>2)&3);
            }
        }finally{f.delete();}
    }
    @Test public void cancellationBeforeWritingAnyFormat()throws Exception{
        File f=track(17);try{for(ExportFormat format:ExportFormat.values()){ByteArrayOutputStream o=new ByteArrayOutputStream();try{ExportCodec.encode(new File[]{f},17,new float[]{1},o,format,new AtomicBoolean(true),p->{});fail();}catch(InterruptedIOException expected){assertEquals(0,o.size());}}}finally{f.delete();}
    }
}
