package io.leostrange.uvr;
import java.util.Arrays;

/** MDX complex STFT layout [1, Lre/Lim/Rre/Rim, frequency, time]. */
final class Spectral {
    final int n,f,t,hop=1024,chunk;
    final float[] hann;
    final ComplexFft fft;
    Spectral(int n,int f,int t){
        this.n=n; this.f=f; this.t=t; chunk=hop*(t-1);
        hann=new float[n]; for(int i=0;i<n;i++) hann[i]=(float)(.5-.5*Math.cos(2*Math.PI*i/n));
        fft=new ComplexFft(n);
    }
    int index(int c,int k,int frame){return (c*f+k)*t+frame;}
    static int reflect(int i,int len){
        int p=2*(len-1); i=Math.floorMod(i,p); return i<len?i:p-i;
    }
    float[] forward(float[][] samples, boolean suppressLow){
        float[] out=new float[4*f*t]; float[] z=new float[2*n];
        for(int c=0;c<2;c++) for(int frame=0;frame<t;frame++){
            Arrays.fill(z,0); int start=frame*hop-n/2;
            for(int j=0;j<n;j++) z[2*j]=samples[c][reflect(start+j,chunk)]*hann[j];
            fft.complexForward(z);
            for(int k=suppressLow?3:0;k<f;k++){out[index(2*c,k,frame)]=z[2*k];out[index(2*c+1,k,frame)]=z[2*k+1];}
        }
        return out;
    }
    float[][] inverse(float[] spec){
        float[][] out=new float[2][chunk]; float[] scale=new float[chunk]; float[] z=new float[2*n];
        for(int c=0;c<2;c++) for(int frame=0;frame<t;frame++){
            Arrays.fill(z,0);
            for(int k=0;k<f;k++){
                float re=spec[index(2*c,k,frame)], im=spec[index(2*c+1,k,frame)];
                if(k==0||k==n/2) im=0;
                z[2*k]=re;z[2*k+1]=im;
                if(k>0&&k<n/2){z[2*(n-k)]=re;z[2*(n-k)+1]=-im;}
            }
            fft.complexInverse(z,true);
            int start=frame*hop-n/2;
            for(int j=0;j<n;j++){
                int pos=start+j;if(pos<0||pos>=chunk)continue;
                out[c][pos]+=z[2*j]*hann[j];
                if(c==0)scale[pos]+=hann[j]*hann[j];
            }
        }
        for(int c=0;c<2;c++)for(int i=0;i<chunk;i++)out[c][i]/=Math.max(scale[i],1e-8f);
        return out;
    }
}
