package io.leostrange.uvr;

import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Aligned decoded original, PCM16 stereo at the same sample rate as the stems. */
final class ReferenceWave {
    static final String NAME="original.wav";
    static File available(File dir,long frames){File f=new File(dir,NAME);return ResultHistory.validFrames(frames)&&f.isFile()&&f.length()==44+frames*4?f:null;}
    static void write(File pcm,File dest,long frames,AtomicBoolean stop)throws IOException{
        if(!ResultHistory.validFrames(frames)||pcm.length()!=frames*8)throw new IOException("Invalid reference PCM");
        boolean done=false;
        try{
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(pcm),65536));Wav out=new Wav(dest)){
                for(long i=0;i<frames;i++){
                    if((i&4095)==0)check(stop);
                    float l=Float.intBitsToFloat(Integer.reverseBytes(in.readInt())),r=Float.intBitsToFloat(Integer.reverseBytes(in.readInt()));
                    if(!Float.isFinite(l)||!Float.isFinite(r))throw new IOException("Invalid reference sample");
                    out.add(l,r);
                }
                check(stop);
            }
            done=true;
        }finally{if(!done)dest.delete();}
    }
    private static void check(AtomicBoolean stop)throws InterruptedIOException{if(stop.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Отменено");}
}
