package io.leostrange.uvr;

/** A single centered window for short audio, minimal overlapping windows for long audio. */
final class DemucsWindows {
    final int size, overlap, hop;
    final long frames, first, count;
    DemucsWindows(int size,int overlap,long frames){
        if(size<=0||overlap<=0||overlap>size/2||frames<=0)throw new IllegalArgumentException("Invalid window plan");
        this.size=size;this.overlap=overlap;this.hop=size-overlap;this.frames=frames;
        first=frames<=size?-(size-frames)/2:-(overlap/2L);
        long excess=Math.max(0,frames-(first+size));
        count=1+excess/hop+(excess%hop==0?0:1);
    }
    long start(long index){if(index<0||index>=count)throw new IndexOutOfBoundsException();return first+index*hop;}
    int from(long index){return (int)Math.max(0,-start(index));}
    int until(long index){return (int)Math.min(index==count-1?size:hop,frames-start(index));}
    boolean last(long index){return index==count-1;}
    int percent(long index){return (int)Math.min(99,1+98*index/count);}
}
