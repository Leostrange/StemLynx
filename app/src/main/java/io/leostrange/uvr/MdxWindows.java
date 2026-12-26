package io.leostrange.uvr;

/** Retain half the overlap as context at both file boundaries. */
final class MdxWindows {
    final int chunk,step,overlap;
    final long length,first,count;
    MdxWindows(int chunk,int step,long length){
        if(chunk<4||step<=0||step>=chunk||length<=0)throw new IllegalArgumentException("Invalid MDX window");
        this.chunk=chunk;this.step=step;this.length=length;overlap=chunk-step;
        first=length<=step?-(chunk-length)/2:-(overlap/2L);
        long excess=Math.max(0,length+(overlap-overlap/2L)-(first+chunk));
        count=1+excess/step+(excess%step==0?0:1);
    }
    long start(long index){if(index<0||index>=count)throw new IndexOutOfBoundsException();return first+index*step;}
    int from(long index){return (int)Math.max(0,-start(index));}
    int until(long index){return (int)Math.min(index==count-1?chunk:step,length-start(index));}
    static float weight(int i,int chunk){return (float)(.5-.5*Math.cos(2*Math.PI*i/(chunk-1)));}
}
