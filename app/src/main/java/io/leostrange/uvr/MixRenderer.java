package io.leostrange.uvr;

import java.io.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

/** Bounded-memory WAV export using exactly the mixer's PCM16 summation. */
final class MixRenderer {
    static final int BLOCK=4096;
    interface Progress {void update(int p);}
    interface PcmSink {void begin(long frames)throws IOException;void write(short[] samples,int count)throws IOException;void finish()throws IOException;}
    static long render(File[] files,long frames,float[] gains,OutputStream output,AtomicBoolean stop,Progress progress)throws IOException{
        try{return render(files,frames,MixDsp.Spec.neutral(gains),output,stop,progress);}catch(IllegalArgumentException|NullPointerException e){throw new IOException("Некорректная громкость",e);}
    }
    static long render(File[] files,long frames,MixDsp.Spec spec,OutputStream output,AtomicBoolean stop,Progress progress)throws IOException{
        if(output==null)throw new IOException("Файл не открыт");
        return renderPcm(files,frames,spec,new PcmSink(){
            final byte[] encoded=new byte[BLOCK*4];
            public void begin(long n)throws IOException{Wav.header(new DataOutputStream(output),n*4);}
            public void write(short[] mixed,int count)throws IOException{for(int i=0;i<count;i++){encoded[i*2]=(byte)mixed[i];encoded[i*2+1]=(byte)(mixed[i]>>8);}output.write(encoded,0,count*2);}
            public void finish()throws IOException{output.flush();}
        },stop,progress);
    }
    static long renderPcm(File[] files,long frames,float[] gains,PcmSink sink,AtomicBoolean stop,Progress progress)throws IOException{
        try{return renderPcm(files,frames,MixDsp.Spec.neutral(gains),sink,stop,progress);}catch(IllegalArgumentException|NullPointerException e){throw new IOException("Некорректные дорожки",e);}
    }
    static long renderPcm(File[] files,long frames,MixDsp.Spec spec,PcmSink sink,AtomicBoolean stop,Progress progress)throws IOException{
        if(files==null||spec==null||files.length!=spec.gains.length||(files.length!=1&&files.length!=2&&files.length!=4)||frames<=0||frames>0xffffffd0L/4||sink==null)throw new IOException("Некорректные дорожки");
        MixDsp.Processor processor=new MixDsp.Processor(spec);
        RandomAccessFile[] in=new RandomAccessFile[files.length];
        long size=frames*4,clipped=0;
        ByteArrayOutputStream bytes=new ByteArrayOutputStream(44);Wav.header(new DataOutputStream(bytes),size);
        byte[] expected=bytes.toByteArray(),actual=new byte[44];
        byte[][] sources=new byte[files.length][BLOCK*4];
        short[] mixed=new short[BLOCK*2];
        try{
            for(int i=0;i<in.length;i++){
                check(stop);in[i]=new RandomAccessFile(files[i],"r");
                if(in[i].length()!=size+44)throw new IOException("Неполная дорожка");
                in[i].readFully(actual);if(!Arrays.equals(actual,expected))throw new IOException("Несовместимый формат дорожки");
            }
            check(stop);sink.begin(frames);
            int last=-1;
            for(long done=0;done<frames;){
                check(stop);int count=(int)Math.min(BLOCK,frames-done);
                for(int i=0;i<in.length;i++)in[i].readFully(sources[i],0,count*4);
                clipped+=processor.mix(sources,mixed,count*2,done,frames);
                check(stop);sink.write(mixed,count*2);done+=count;
                int p=(int)Math.min(99,done*100/frames);if(p!=last){progress.update(p);last=p;}
            }
            check(stop);sink.finish();return clipped;
        }finally{for(RandomAccessFile f:in)if(f!=null)try{f.close();}catch(IOException ignored){}}
    }
    static void check(AtomicBoolean stop)throws InterruptedIOException{if(stop.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Экспорт отменён");}
}
