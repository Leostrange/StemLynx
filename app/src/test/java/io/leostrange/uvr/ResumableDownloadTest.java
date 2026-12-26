package io.leostrange.uvr;

import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;

public class ResumableDownloadTest {
    @Rule public TemporaryFolder tmp=new TemporaryFolder();
    private static final String MIRROR="https://mirror.invalid/model",SOURCE="https://source.invalid/model";
    private byte[] data(int n){byte[] b=new byte[n];new Random(17).nextBytes(b);return b;}
    private String sha(byte[] b)throws Exception{File p=tmp.newFile();Files.write(p.toPath(),b);return ModelCatalog.sha256(p);}
    private static class Reply extends HttpURLConnection {
        final byte[] body;final int code;final String range;final long length;
        Reply(int code,String range,long length,byte[] body)throws Exception{super(new URL(MIRROR));this.code=code;this.range=range;this.length=length;this.body=body;}
        @Override public int getResponseCode(){return code;}
        @Override public long getContentLengthLong(){return length;}
        @Override public String getHeaderField(String key){return "Content-Range".equals(key)?range:null;}
        @Override public InputStream getInputStream(){return new ByteArrayInputStream(body);}
        @Override public void connect(){}
        @Override public void disconnect(){}
        @Override public boolean usingProxy(){return false;}
    }
    private static Reply range(byte[] b,int start,int end)throws Exception{return new Reply(206,"bytes "+start+"-"+end+"/"+b.length,end-start+1,Arrays.copyOfRange(b,start,end+1));}
    private static Reply full(byte[] b)throws Exception{return new Reply(200,null,b.length,b);}
    private void run(File f,byte[] b,AtomicBoolean stop,ResumableDownload.Progress progress,ResumableDownload.Open open)throws Exception{
        ResumableDownload.download(MIRROR,SOURCE,f,b.length,sha(b),stop,progress,open);
    }
    private void writePrefix(File f,byte[] b,int n)throws IOException{Files.write(f.toPath(),Arrays.copyOf(b,n));}
    @Test public void resumeAfterRestartUsesExactRange()throws Exception{
        byte[] b=data(1000);File f=tmp.newFile();writePrefix(f,b,321);
        Reply r=range(b,321,b.length-1);run(f,b,new AtomicBoolean(),n->{},u->r);
        assertEquals("bytes=321-",r.getRequestProperty("Range"));assertArrayEquals(b,Files.readAllBytes(f.toPath()));
    }
    @Test public void ignoredRangeRestartsNotAppends()throws Exception{
        byte[] b=data(1000);File f=tmp.newFile();Files.write(f.toPath(),new byte[200]);
        Reply r=full(b);run(f,b,new AtomicBoolean(),n->{},u->r);
        assertEquals("bytes=200-",r.getRequestProperty("Range"));assertArrayEquals(b,Files.readAllBytes(f.toPath()));
    }
    @Test public void shortBodyRetriesWithNewOffset()throws Exception{
        byte[] b=data(1000);File f=tmp.newFile();
        Reply first=new Reply(200,null,b.length,Arrays.copyOf(b,400)),second=range(b,400,999);
        Queue<Reply> q=new ArrayDeque<>(Arrays.asList(first,second));run(f,b,new AtomicBoolean(),n->{},u->q.remove());
        assertNull(first.getRequestProperty("Range"));assertEquals("bytes=400-",second.getRequestProperty("Range"));assertArrayEquals(b,Files.readAllBytes(f.toPath()));assertTrue(q.isEmpty());
    }
    @Test public void boundedPartialRangesContinue()throws Exception{
        byte[] b=data(1000);File f=tmp.newFile();writePrefix(f,b,200);
        Reply a=range(b,200,599),c=range(b,600,999);Queue<Reply> q=new ArrayDeque<>(Arrays.asList(a,c));
        run(f,b,new AtomicBoolean(),n->{},u->q.remove());assertEquals("bytes=600-",c.getRequestProperty("Range"));assertArrayEquals(b,Files.readAllBytes(f.toPath()));
    }
    @Test public void rejectsWrongRangeAndLengthWithoutAppending()throws Exception{
        byte[] b=data(1000);File f=tmp.newFile();writePrefix(f,b,200);
        for(Reply r:new Reply[]{range(b,201,999),new Reply(206,"bytes 200-999/1000",700,Arrays.copyOfRange(b,200,1000)),new Reply(206,"bytes 200-999/1001",800,new byte[800])}){
            try{run(f,b,new AtomicBoolean(),n->{},u->r);fail();}catch(ProtocolException expected){}
            assertArrayEquals(Arrays.copyOf(b,200),Files.readAllBytes(f.toPath()));
        }
    }
    @Test public void cancelKeepsPrefixAndNextCallCompletes()throws Exception{
        byte[] b=data(180000);File f=tmp.newFile();Reply first=full(b);AtomicBoolean stop=new AtomicBoolean();
        try{run(f,b,stop,n->{if(n>=65536)stop.set(true);},u->first);fail();}catch(InterruptedIOException expected){}
        int saved=(int)f.length();assertTrue(saved>0&&saved<b.length);assertArrayEquals(Arrays.copyOf(b,saved),Files.readAllBytes(f.toPath()));
        Reply next=range(b,saved,b.length-1);run(f,b,new AtomicBoolean(),n->{},u->next);assertEquals("bytes="+saved+"-",next.getRequestProperty("Range"));assertArrayEquals(b,Files.readAllBytes(f.toPath()));
    }
    @Test public void corruptCompleteFileIsDiscarded()throws Exception{
        byte[] b=data(1000);File f=tmp.newFile();Reply r=full(new byte[1000]);
        try{run(f,b,new AtomicBoolean(),n->{},u->r);fail();}catch(IOException expected){assertTrue(expected.getMessage().contains("SHA-256"));}
        assertFalse(f.exists());
    }
    @Test public void mirrorMissingFallsBackWithCorrectOffset()throws Exception{
        byte[] b=data(1000);File f=tmp.newFile();writePrefix(f,b,345);
        Reply unavailable=new Reply(404,null,0,new byte[0]),r=range(b,345,999);
        List<String> urls=new ArrayList<>();run(f,b,new AtomicBoolean(),n->{},u->{urls.add(u);return u.equals(MIRROR)?unavailable:r;});
        assertEquals(Arrays.asList(MIRROR,SOURCE),urls);assertEquals("bytes=345-",r.getRequestProperty("Range"));assertArrayEquals(b,Files.readAllBytes(f.toPath()));
    }
    @Test public void verifiedCompleteFileSkipsNetwork()throws Exception{
        byte[] b=data(1000);File f=tmp.newFile();Files.write(f.toPath(),b);
        run(f,b,new AtomicBoolean(),n->{},u->{throw new AssertionError("network");});assertArrayEquals(b,Files.readAllBytes(f.toPath()));
    }
    @Test public void overlongResponseRollsBackPrefix()throws Exception{
        byte[] b=data(1000);File f=tmp.newFile();writePrefix(f,b,200);
        Reply r=new Reply(206,"bytes 200-999/1000",800,new byte[801]);
        try{run(f,b,new AtomicBoolean(),n->{},u->r);fail();}catch(ProtocolException expected){}
        assertArrayEquals(Arrays.copyOf(b,200),Files.readAllBytes(f.toPath()));
    }
}
