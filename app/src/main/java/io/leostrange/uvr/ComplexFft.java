package io.leostrange.uvr;
import java.util.Arrays;

/** Portable complex FFT: radix-2, with a precomputed Bluestein convolution
 * for UVR lengths such as 6144 and 7680. No Android hidden APIs. */
final class ComplexFft {
    final int n,m;
    final int[] reverse;
    final double[] cos,sin, ar,ai,br,bi,cr,ci;
    ComplexFft(int n){
        if(n<2)throw new IllegalArgumentException("FFT size");
        this.n=n;int p=1;while(p<2*n-1)p<<=1;
        m=(n&(n-1))==0?n:p;
        reverse=new int[m];int bits=Integer.numberOfTrailingZeros(m);
        for(int i=0;i<m;i++)reverse[i]=Integer.reverse(i)>>>(32-bits);
        cos=new double[m/2];sin=new double[m/2];
        for(int k=0;k<m/2;k++){double a=2*Math.PI*k/m;cos[k]=Math.cos(a);sin[k]=Math.sin(a);}
        ar=new double[m];ai=new double[m];br=new double[m==n?0:m];bi=new double[m==n?0:m];cr=new double[m==n?0:n];ci=new double[m==n?0:n];
        if(m!=n){
            for(int i=0;i<n;i++){double a=Math.PI*((long)i*i%(2L*n))/n;cr[i]=Math.cos(a);ci[i]=Math.sin(a);br[i]=cr[i];bi[i]=ci[i];if(i>0){br[m-i]=cr[i];bi[m-i]=ci[i];}}
            radix(br,bi,false);
        }
    }
    void radix(double[] r,double[] v,boolean inverse){
        for(int i=0;i<m;i++){int j=reverse[i];if(j>i){double x=r[i];r[i]=r[j];r[j]=x;x=v[i];v[i]=v[j];v[j]=x;}}
        for(int size=2;size<=m;size<<=1){
            int half=size/2,stride=m/size;
            for(int start=0;start<m;start+=size)for(int j=0;j<half;j++){
                int a=start+j,b=a+half,k=j*stride;double c=cos[k],s=inverse?sin[k]:-sin[k];
                double u=r[b]*c-v[b]*s,w=r[b]*s+v[b]*c;
                r[b]=r[a]-u;v[b]=v[a]-w;r[a]+=u;v[a]+=w;
            }
        }
        if(inverse)for(int i=0;i<m;i++){r[i]/=m;v[i]/=m;}
    }
    void complexForward(float[] z){transform(z,false);}
    void complexInverse(float[] z,boolean scale){transform(z,true);if(!scale)for(int i=0;i<2*n;i++)z[i]*=n;}
    void transform(float[] z,boolean inverse){
        if(z.length!=2*n)throw new IllegalArgumentException("FFT buffer size");
        if(m==n){
            for(int i=0;i<n;i++){ar[i]=z[2*i];ai[i]=z[2*i+1];}
            radix(ar,ai,inverse);
            for(int i=0;i<n;i++){z[2*i]=(float)ar[i];z[2*i+1]=(float)ai[i];}
            return;
        }
        Arrays.fill(ar,0);Arrays.fill(ai,0);
        for(int i=0;i<n;i++){double r=z[2*i],v=inverse?-z[2*i+1]:z[2*i+1];ar[i]=r*cr[i]+v*ci[i];ai[i]=v*cr[i]-r*ci[i];}
        radix(ar,ai,false);
        for(int i=0;i<m;i++){double r=ar[i]*br[i]-ai[i]*bi[i],v=ar[i]*bi[i]+ai[i]*br[i];ar[i]=r;ai[i]=v;}
        radix(ar,ai,true);
        for(int i=0;i<n;i++){double r=ar[i]*cr[i]+ai[i]*ci[i],v=ai[i]*cr[i]-ar[i]*ci[i];z[2*i]=(float)(inverse?r/n:r);z[2*i+1]=(float)(inverse?-v/n:v);}
    }
}
