package io.leostrange.uvr;
import java.io.*;
final class Wav implements Closeable {
    private final File dest;
    private final OutputStream out;
    private long bytes;
    Wav(File dest)throws IOException{
        this.dest=dest;out=new BufferedOutputStream(new FileOutputStream(dest),65536);
        out.write(new byte[44]);
    }
    void add(float left,float right)throws IOException{
        if(bytes>0xffffffd0L-4)throw new IOException("WAV превышает 4 ГБ");
        int l=pcm(left),r=pcm(right);out.write(l);out.write(l>>>8);out.write(r);out.write(r>>>8);bytes+=4;
    }
    static int pcm(float x){return Math.max(-32768,Math.min(32767,Math.round(x*32768)));}
    private static void le16(DataOutput f,int v)throws IOException{f.write(v);f.write(v>>>8);}
    private static void le32(DataOutput f,long v)throws IOException{for(int i=0;i<4;i++)f.write((int)(v>>>(8*i)));}
    static void header(DataOutput f,long bytes)throws IOException{
        if(bytes<0||bytes>0xffffffd0L||bytes%4!=0)throw new IOException("Недопустимый размер WAV");
        f.writeBytes("RIFF");le32(f,bytes+36);f.writeBytes("WAVEfmt ");le32(f,16);
        le16(f,1);le16(f,2);le32(f,44100);le32(f,176400);le16(f,4);le16(f,16);f.writeBytes("data");le32(f,bytes);
    }
    /** App-produced files have exactly this PCM16 header. A zero placeholder
     * from an interrupted writer is not a completed result, even at full length. */
    static boolean valid(File file,long frames){
        if(!ResultHistory.validFrames(frames)||!file.isFile()||file.length()!=44+frames*4)return false;
        try{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream(44);
            try(DataOutputStream expected=new DataOutputStream(bytes)){header(expected,frames*4);}
            byte[] actual=new byte[44];
            try(RandomAccessFile r=new RandomAccessFile(file,"r")){r.readFully(actual);}
            return java.util.Arrays.equals(bytes.toByteArray(),actual);
        }catch(IOException|RuntimeException e){return false;}
    }
    public void close()throws IOException{
        out.close();
        try(RandomAccessFile f=new RandomAccessFile(dest,"rw")){header(f,bytes);}
    }
}
