package io.leostrange.uvr;

/** One bounded ring of PCM actually accepted by AudioTrack, only when a visible viewer requests it. */
final class SpectrumMonitor {
    static final SpectrumMonitor INSTANCE=new SpectrumMonitor();
    static final int FRAMES=4096,SAMPLES=FRAMES*2;
    private volatile String activeJob;
    private Object owner;private long epoch=-1,serial;
    private int write,filled;private final short[] ring=new short[SAMPLES];
    synchronized void enable(Object owner,String job){
        if(owner==this.owner&&job.equals(activeJob))return;
        this.owner=owner;activeJob=job;clear(-1);
    }
    synchronized void disable(Object owner){
        if(this.owner==owner){activeJob=null;this.owner=null;clear(-1);}
    }
    private void clear(long epoch){this.epoch=epoch;write=filled=0;serial++;}
    void restart(String job,long epoch){
        if(!job.equals(activeJob))return;
        synchronized(this){if(job.equals(activeJob))clear(epoch);}
    }
    void offer(String job,long epoch,short[] pcm,int offset,int count){
        if(!job.equals(activeJob)||count<=0)return;
        // AudioTrack stereo writes are frame aligned. Ignore a partial frame defensively.
        if((offset&1)!=0){offset++;count--;}count&=~1;
        if(count<=0)return;
        synchronized(this){
            if(!job.equals(activeJob))return;
            if(this.epoch!=epoch)clear(epoch);
            if(count>SAMPLES){offset+=count-SAMPLES;count=SAMPLES;}
            int first=Math.min(count,SAMPLES-write);
            System.arraycopy(pcm,offset,ring,write,first);
            if(count>first)System.arraycopy(pcm,offset+first,ring,0,count-first);
            write=(write+count)%SAMPLES;filled=Math.min(SAMPLES,filled+count);serial++;
        }
    }
    /** Returns -1 if a fresh full window for this viewer/transport revision is unavailable. */
    synchronized long copy(Object owner,String job,long epoch,long previous,short[] dest){
        if(this.owner!=owner||!job.equals(activeJob)||this.epoch!=epoch||filled!=SAMPLES||serial==previous)return -1;
        int first=SAMPLES-write;System.arraycopy(ring,write,dest,0,first);System.arraycopy(ring,0,dest,first,write);return serial;
    }
}
