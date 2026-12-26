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
        try{return render(files,MixRange.full(frames),spec,output,stop,progress);}catch(IllegalArgumentException e){throw new IOException("Некорректная длина",e);}
    }
    static long render(File[] files,MixRange range,MixDsp.Spec spec,OutputStream output,AtomicBoolean stop,Progress progress)throws IOException{
        if(output==null)throw new IOException("Файл не открыт");
        return renderPcm(files,range,spec,new PcmSink(){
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
        try{return renderPcm(files,MixRange.full(frames),spec,sink,stop,progress);}catch(IllegalArgumentException e){throw new IOException("Некорректная длина",e);}
    }
    static long renderPcm(File[] files,MixRange range,MixDsp.Spec spec,PcmSink sink,AtomicBoolean stop,Progress progress)throws IOException{
        if(files==null||range==null||spec==null||files.length!=spec.gains.length||(files.length!=1&&files.length!=2&&files.length!=4)||sink==null)throw new IOException("Некорректные дорожки");
        RandomAccessFile[] in=new RandomAccessFile[files.length];
        long size=range.total*4;
        ByteArrayOutputStream bytes=new ByteArrayOutputStream(44);Wav.header(new DataOutputStream(bytes),size);
        byte[] expected=bytes.toByteArray(),actual=new byte[44];
        byte[][] sources=new byte[files.length][BLOCK*4];short[] mixed=new short[BLOCK*2];
        try{
            for(int i=0;i<in.length;i++){
                check(stop);in[i]=new RandomAccessFile(files[i],"r");
                if(in[i].length()!=size+44)throw new IOException("Неполная дорожка");
                in[i].readFully(actual);if(!Arrays.equals(actual,expected))throw new IOException("Несовместимый формат дорожки");
            }
            double scale=1;
            if(range.normalize)scale=MixRange.normalizationGain(pass(in,sources,mixed,range,spec,null,1,stop,p->progress.update(p/2)).peak);
            check(stop);sink.begin(range.frames());
            Pass result=pass(in,sources,mixed,range,spec,sink,scale,stop,p->progress.update(range.normalize?50+p/2:p));
            check(stop);sink.finish();return result.clipped;
        }finally{for(RandomAccessFile f:in)if(f!=null)try{f.close();}catch(IOException ignored){}}
    }
    private static final class Pass {long clipped;double peak;}
    private static Pass pass(RandomAccessFile[] in,byte[][] sources,short[] mixed,MixRange range,MixDsp.Spec spec,PcmSink sink,double scale,AtomicBoolean stop,Progress progress)throws IOException{
        MixDsp.Processor processor=new MixDsp.Processor(spec);Pass result=new Pass();
        // Preserve filter history and full-track fades. Without EQ no prefix is needed.
        long readStart=spec.hasEq()?0:range.start;for(RandomAccessFile f:in)f.seek(44+readStart*4);
        int last=-1;
        for(long pos=readStart;pos<range.end;){
            check(stop);long boundary=pos<range.start?range.start:range.end;int count=(int)Math.min(BLOCK,boundary-pos);
            for(int i=0;i<in.length;i++)in[i].readFully(sources[i],0,count*4);
            int clipped=processor.mix(sources,mixed,count*2,pos,range.total,scale);
            if(pos>=range.start){result.clipped+=clipped;result.peak=Math.max(result.peak,processor.peak());if(sink!=null){check(stop);sink.write(mixed,count*2);}}
            pos+=count;int p=(int)Math.min(99,(pos-readStart)*100/(range.end-readStart));if(p!=last){progress.update(p);last=p;}
        }
        return result;
    }
    static void check(AtomicBoolean stop)throws InterruptedIOException{if(stop.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Экспорт отменён");}
}
