package io.leostrange.uvr;

import java.util.Arrays;

/** Hann-window FFT, logarithmic peak bands; stereo power averaging avoids phase cancellation. */
final class SpectrumAnalyzer {
    static final int BANDS=32,N=SpectrumMonitor.FRAMES,RATE=44100;
    static final float FLOOR=-72f,MIN_HZ=40f,MAX_HZ=20000f;
    private final ComplexFft fft=new ComplexFft(N);
    private final float[] packed=new float[N*2],window=new float[N];
    private final int[] bins=new int[N/2];
    private final double invWindow;
    SpectrumAnalyzer(){
        double sum=0;for(int i=0;i<N;i++){window[i]=(float)(.5-.5*Math.cos(2*Math.PI*i/(N-1)));sum+=window[i];}
        invWindow=2/sum;
        for(int k=0;k<bins.length;k++)bins[k]=band(k*(double)RATE/N);
    }
    static int band(double hz){
        if(hz<MIN_HZ||hz>=MAX_HZ)return -1;
        return Math.min(BANDS-1,(int)(BANDS*Math.log(hz/MIN_HZ)/Math.log(MAX_HZ/MIN_HZ)));
    }
    void analyze(short[] pcm,float[] db){
        if(pcm.length!=N*2||db.length!=BANDS)throw new IllegalArgumentException("Invalid spectrum buffers");
        for(int i=0;i<N;i++){float w=window[i]/32768f;packed[i*2]=pcm[i*2]*w;packed[i*2+1]=pcm[i*2+1]*w;}
        fft.complexForward(packed);Arrays.fill(db,FLOOR);
        // Packing L+iR gives both real transforms using conjugate symmetry.
        for(int k=1;k<N/2;k++){
            int b=bins[k];if(b<0)continue;
            double a=packed[k*2],c=packed[k*2+1],d=packed[(N-k)*2],e=packed[(N-k)*2+1];
            double lr=(a+d)*.5,li=(c-e)*.5,rr=(c+e)*.5,ri=(d-a)*.5;
            double power=(lr*lr+li*li+rr*rr+ri*ri)*.5*invWindow*invWindow;
            if(power>0)db[b]=Math.max(db[b],(float)Math.min(0,10*Math.log10(power)));
        }
    }
}
