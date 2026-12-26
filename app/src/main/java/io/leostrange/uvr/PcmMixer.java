package io.leostrange.uvr;

import java.io.*;

/** All stems share a sample clock and interleaved stereo PCM16 frames. */
final class PcmMixer {
    static float[] gains(float[] volumes, boolean[] mute, boolean[] solo){
        boolean any=false;for(boolean s:solo)any|=s;
        float[] out=new float[volumes.length];
        for(int i=0;i<out.length;i++)out[i]=mute[i]||(any&&!solo[i])?0:Math.max(0,Math.min(1,volumes[i]));
        return out;
    }
    static int mix(byte[][] sources, float[] gains, short[] out, int samples){
        int clipped=0;
        for(int j=0;j<samples;j++){
            float sum=0;int k=j*2;
            for(int i=0;i<sources.length;i++){byte[] b=sources[i];short s=(short)((b[k]&255)|(b[k+1]<<8));sum+=s*gains[i];}
            int value=Math.round(sum);if(value>32767||value< -32768)clipped++;
            out[j]=(short)Math.max(-32768,Math.min(32767,value));
        }
        return clipped;
    }
    static long toFrame(long ms,long frames){return Math.max(0,Math.min(frames,ms*44100L/1000L));}
    static float[] peaks(File file,long frames,int bins)throws IOException{
        float[] out=new float[bins];byte[] block=new byte[4096];
        try(RandomAccessFile r=new RandomAccessFile(file,"r")){
            for(int i=0;i<bins;i++){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                long first=frames*i/bins,end=frames*(i+1)/bins;long count=end-first;
                if(count<=0)continue;int windows=(int)Math.min(8,Math.max(1,count/1024));
                int peak=0;
                for(int w=0;w<windows;w++){
                    int n=(int)Math.min(1024,count);long pos=first+(count-n)*w/Math.max(1,windows-1);
                    r.seek(44+pos*4);r.readFully(block,0,n*4);
                    for(int j=0;j<n*4;j+=2){int sample=(short)((block[j]&255)|(block[j+1]<<8));peak=Math.max(peak,Math.abs(sample));}
                }
                out[i]=peak/32768f;
            }
        }
        return out;
    }
}
