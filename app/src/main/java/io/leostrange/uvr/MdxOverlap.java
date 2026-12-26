package io.leostrange.uvr;

/** For hop >= half the window only the unfinished tail can overlap the next window.
 * Arithmetic order matches the former full-window shift/accumulate implementation. */
final class MdxOverlap {
    private final int chunk,step,overlap;private final float[] window,weights;private final float[][] tail;
    private boolean previous;
    MdxOverlap(int chunk,int step){
        if(chunk<=0||step<=0||step>=chunk||step<chunk-step)throw new IllegalArgumentException("Unsupported overlap");
        this.chunk=chunk;this.step=step;overlap=chunk-step;
        window=new float[chunk];for(int i=0;i<chunk;i++)window[i]=MdxWindows.weight(i,chunk);
        weights=new float[overlap];tail=new float[2][overlap];
    }
    float sample(float[][] stem,int channel,int i){
        float w=window[i];
        float sum=previous&&i<overlap?tail[channel][i]:0f;
        float weight=previous&&i<overlap?weights[i]:0f;
        sum+=stem[channel][i]*w;weight+=w;
        return sum/Math.max(1e-8f,weight);
    }
    void advance(float[][] stem){
        for(int i=0;i<overlap;i++){
            int pos=step+i;float w=window[pos];weights[i]=0f+w;
            tail[0][i]=0f+stem[0][pos]*w;tail[1][i]=0f+stem[1][pos]*w;
        }
        previous=true;
    }
    long bytes(){return 4L*(chunk+3L*overlap);}
}
