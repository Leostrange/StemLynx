package io.leostrange.uvr;
import android.content.Context;
import android.media.*;
import android.net.Uri;
import java.io.*;
import java.nio.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class AudioDecode {
    static void check(AtomicBoolean stop)throws InterruptedIOException{if(stop.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Отменено");}
    /** Decode one audio track to stereo 44.1 kHz interleaved little-endian float32 PCM on disk. */
    static long decode(Context ctx,Uri uri,File dest,AtomicBoolean stop)throws Exception{
        MediaExtractor ex=new MediaExtractor();MediaCodec codec=null;
        try(OutputStream raw=new BufferedOutputStream(new FileOutputStream(dest),65536)){
            ex.setDataSource(ctx,uri,null);
            MediaFormat fmt=null;
            for(int i=0;i<ex.getTrackCount();i++){MediaFormat f=ex.getTrackFormat(i);String mime=f.getString(MediaFormat.KEY_MIME);if(mime!=null&&mime.startsWith("audio/")){ex.selectTrack(i);fmt=f;break;}}
            if(fmt==null)throw new IOException("Аудиодорожка не найдена");
            codec=MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));codec.configure(fmt,null,null,0);codec.start();
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            boolean inputEnd=false,outputEnd=false; int rate=fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE),channels=fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT),encoding=AudioFormat.ENCODING_PCM_16BIT;
            Resampler rs=new Resampler(raw,rate);
            while(!outputEnd){
                check(stop);
                if(!inputEnd){
                    int i=codec.dequeueInputBuffer(10000);
                    if(i>=0){ByteBuffer b=codec.getInputBuffer(i);b.clear();int read=ex.readSampleData(b,0);
                        if(read<0){codec.queueInputBuffer(i,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEnd=true;}
                        else{codec.queueInputBuffer(i,0,read,ex.getSampleTime(),0);ex.advance();}
                    }
                }
                int i=codec.dequeueOutputBuffer(info,10000);
                if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    MediaFormat o=codec.getOutputFormat();rate=o.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=o.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    encoding=o.containsKey(MediaFormat.KEY_PCM_ENCODING)?o.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;
                    if(rs.rate!=rate){if(rs.inputFrames!=0)throw new IOException("Изменение частоты в середине файла");rs=new Resampler(raw,rate);}
                }else if(i>=0){
                    try{
                        if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                            ByteBuffer b=codec.getOutputBuffer(i).duplicate().order(ByteOrder.nativeOrder());b.position(info.offset);b.limit(info.offset+info.size);
                            if(channels<1||channels>2)throw new IOException("Поддерживаются моно и стерео");
                            if(encoding!=AudioFormat.ENCODING_PCM_FLOAT&&encoding!=AudioFormat.ENCODING_PCM_16BIT)throw new IOException("Неподдерживаемый PCM формат: "+encoding);
                            int bytes=encoding==AudioFormat.ENCODING_PCM_FLOAT?4:2;
                            while(b.remaining()>=bytes*channels){
                                float l=sample(b,encoding),r=channels==1?l:sample(b,encoding);rs.add(l,r);
                            }
                        }
                    }finally{codec.releaseOutputBuffer(i,false);}
                    outputEnd=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                }
            }
            rs.finish();if(rs.outputFrames==0)throw new IOException("Пустой аудиофайл");return rs.outputFrames;
        }finally{if(codec!=null){try{codec.stop();}catch(Exception ignored){}codec.release();}ex.release();}
    }
    private static float sample(ByteBuffer b,int encoding){return encoding==AudioFormat.ENCODING_PCM_FLOAT?b.getFloat():b.getShort()/32768f;}
    static final class Resampler {
        final OutputStream out; final int rate; long inputFrames,outputFrames; float pl,pr;
        Resampler(OutputStream out,int rate){if(rate<=0)throw new IllegalArgumentException();this.out=out;this.rate=rate;}
        void add(float l,float r)throws IOException{
            long idx=inputFrames++;
            if(idx==0){pl=l;pr=r;write(l,r);return;}
            while(outputFrames*(long)rate<=idx*44100L){
                double a=(outputFrames*(double)rate-(idx-1)*44100.0)/44100.0;
                write((float)(pl+(l-pl)*a),(float)(pr+(r-pr)*a));
            }pl=l;pr=r;
        }
        void finish()throws IOException{while(outputFrames*(long)rate<inputFrames*44100L)write(pl,pr);}
        void write(float l,float r)throws IOException{writeFloat(l);writeFloat(r);outputFrames++;}
        void writeFloat(float x)throws IOException{int b=Float.floatToIntBits(x);for(int i=0;i<4;i++)out.write(b>>>(8*i));}
    }
}
