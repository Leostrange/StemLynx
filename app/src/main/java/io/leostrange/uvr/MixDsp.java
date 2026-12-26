package io.leostrange.uvr;



/** Shared real-time/offline DSP. Neutral controls use the existing exact PCM mixer. */
final class MixDsp {
    static final int RATE=44100,MAX_FADE=5*RATE;
    static final class Spec {
        final float[] gains,pan,eq,param;final long fadeIn,fadeOut;final int compressor;final boolean limiter;
        Spec(float[] gains,float[] pan,float[] eq,long fadeIn,long fadeOut){
            this(gains,pan,eq,fadeIn,fadeOut,0,false);
        }
        Spec(float[] gains,float[] pan,float[] eq,long fadeIn,long fadeOut,int compressor,boolean limiter){
            this(gains,pan,eq,fadeIn,fadeOut,compressor,limiter,ParametricEq.defaults(gains==null?0:gains.length));
        }
        Spec(float[] gains,float[] pan,float[] eq,long fadeIn,long fadeOut,int compressor,boolean limiter,float[] param){
            MasterDynamics.validate(compressor);this.compressor=compressor;this.limiter=limiter;
            if(gains==null||pan==null||eq==null||pan.length!=gains.length||eq.length!=gains.length*3||fadeIn<0||fadeOut<0||fadeIn>MAX_FADE||fadeOut>MAX_FADE)throw new IllegalArgumentException("Invalid mixer controls");
            ParametricEq.validate(param,gains.length);this.param=param.clone();this.gains=gains.clone();this.pan=pan.clone();this.eq=eq.clone();this.fadeIn=fadeIn;this.fadeOut=fadeOut;
            for(float x:gains)if(!Float.isFinite(x)||x<0||x>1)throw new IllegalArgumentException("Invalid gain");
            for(float x:pan)if(!Float.isFinite(x)||x< -1||x>1)throw new IllegalArgumentException("Invalid balance");
            for(float x:eq)if(!Float.isFinite(x)||x< -12||x>12)throw new IllegalArgumentException("Invalid EQ");
        }
        static Spec neutral(float[] gains){return new Spec(gains,new float[gains.length],new float[gains.length*3],0,0);}
        boolean hasEq(){if(ParametricEq.active(param))return true;for(float x:eq)if(x!=0)return true;return false;}
        boolean hasDynamics(){return compressor!=0||limiter;}
        boolean hasHistory(){return hasEq()||hasDynamics();}
        boolean neutral(){if(hasDynamics()||ParametricEq.active(param)||fadeIn!=0||fadeOut!=0)return false;for(float x:pan)if(x!=0)return false;for(float x:eq)if(x!=0)return false;return true;}
    }
    static double fade(long frame,long frames,long in,long out){
        double v=1;
        if(in>0)v=Math.min(v,frame/(double)Math.max(1,Math.min(frames,in)-1));
        if(out>0)v=Math.min(v,(frames-1-frame)/(double)Math.max(1,Math.min(frames,out)-1));
        return Math.max(0,Math.min(1,v));
    }
    static final class Processor {
        private Spec spec;private final Biquad[][] filters;private final int count;private double peak;private final MasterDynamics dynamics=new MasterDynamics();
        Processor(Spec initial){count=initial.gains.length;filters=new Biquad[count*2][5];update(initial);}
        void update(Spec next){
            if(spec==next)return;
            if(next.gains.length!=count)throw new IllegalArgumentException("Track count changed");
            for(int i=0;i<count;i++)for(int b=0;b<3;b++)if(spec==null||spec.eq[i*3+b]!=next.eq[i*3+b]){
                for(int c=0;c<2;c++)filters[i*2+c][b]=next.eq[i*3+b]==0?null:Biquad.at(b,next.eq[i*3+b]);
            }
            for(int i=0;i<count;i++)for(int b=0;b<2;b++){
                int k=i*ParametricEq.STRIDE+b*3;
                if(spec==null||spec.param[k]!=next.param[k]||spec.param[k+1]!=next.param[k+1]||spec.param[k+2]!=next.param[k+2]){
                    for(int c=0;c<2;c++)filters[i*2+c][b+3]=next.param[k]==0?null:Biquad.bell(ParametricEq.FREQUENCIES[(int)next.param[k+1]],ParametricEq.Q[(int)next.param[k+2]],next.param[k]);
                }
            }
            dynamics.configure(next.compressor,next.limiter);spec=next;
        }
        void reset(){dynamics.reset();for(Biquad[] channel:filters)for(Biquad b:channel)if(b!=null)b.reset();}
        int mix(byte[][] sources,short[] out,int samples,long start,long total){
            return mix(sources,out,samples,start,total,1);
        }
        double peak(){return peak;}
        int mix(byte[][] sources,short[] out,int samples,long start,long total,double scale){
            peak=0;int clipped=0;
            if(spec.neutral()){
                for(int j=0;j<samples;j++){
                    int k=j*2;float sum=0;
                    for(int i=0;i<count;i++){byte[] b=sources[i];short x=(short)((b[k]&255)|(b[k+1]<<8));sum+=x*spec.gains[i];}
                    double value=sum*scale;peak=Math.max(peak,Math.abs(value));long v=scale==1?Math.round(sum):Math.round(value);
                    if(v>32767||v< -32768)clipped++;out[j]=(short)Math.max(-32768,Math.min(32767,v));
                }return clipped;
            }
            boolean hasDynamics=spec.hasDynamics();
            for(int j=0;j<samples;j+=2){
                double left=sum(sources,j,0),right=sum(sources,j+1,1);
                double fade=fade(start+j/2,total,spec.fadeIn,spec.fadeOut);
                left*=fade;right*=fade;
                double gain=hasDynamics?dynamics.gain(Math.max(Math.abs(left),Math.abs(right))):1;
                left*=gain*scale;right*=gain*scale;
                peak=Math.max(peak,Math.max(Math.abs(left),Math.abs(right)));
                long l=Math.round(left),r=Math.round(right);
                if(l>32767||l< -32768)clipped++;if(r>32767||r< -32768)clipped++;
                out[j]=(short)Math.max(-32768,Math.min(32767,l));out[j+1]=(short)Math.max(-32768,Math.min(32767,r));
            }
            return clipped;
        }
        private double sum(byte[][] sources,int j,int c){
            int k=j*2;double sum=0;
            for(int i=0;i<count;i++){
                byte[] src=sources[i];double x=(short)((src[k]&255)|(src[k+1]<<8));
                for(Biquad b:filters[i*2+c])if(b!=null)x=b.run(x);
                float pan=spec.pan[i];double balance=c==0?(pan>0?1-pan:1):(pan<0?1+pan:1);
                sum+=x*spec.gains[i]*balance;
            }
            return sum;
        }
    }
    /** Each channel has independent filter state; dynamics applies the same gain to both. */
    /** RBJ low shelf (200 Hz), peaking band (1 kHz, Q=.8), high shelf (5 kHz). */
    private static final class Biquad {
        final double b0,b1,b2,a1,a2;double z1,z2;
        Biquad(double b0,double b1,double b2,double a0,double a1,double a2){this.b0=b0/a0;this.b1=b1/a0;this.b2=b2/a0;this.a1=a1/a0;this.a2=a2/a0;}
        void reset(){z1=z2=0;}
        double run(double x){double y=b0*x+z1;z1=b1*x-a1*y+z2;z2=b2*x-a2*y;return y;}
        static Biquad bell(double frequency,double q,float db){
            double A=Math.pow(10,db/40d),w=2*Math.PI*frequency/RATE,c=Math.cos(w),alpha=Math.sin(w)/(2*q);
            return new Biquad(1+alpha*A,-2*c,1-alpha*A,1+alpha/A,-2*c,1-alpha/A);
        }
        static Biquad at(int band,float db){
            double A=Math.pow(10,db/40d),w=2*Math.PI*(band==0?200:band==1?1000:5000)/RATE,c=Math.cos(w),s=Math.sin(w);
            if(band==1){double alpha=s/(2*.8);return new Biquad(1+alpha*A,-2*c,1-alpha*A,1+alpha/A,-2*c,1-alpha/A);}
            double beta=2*Math.sqrt(A)*s/Math.sqrt(2);
            if(band==0)return new Biquad(A*((A+1)-(A-1)*c+beta),2*A*((A-1)-(A+1)*c),A*((A+1)-(A-1)*c-beta),(A+1)+(A-1)*c+beta,-2*((A-1)+(A+1)*c),(A+1)+(A-1)*c-beta);
            return new Biquad(A*((A+1)+(A-1)*c+beta),-2*A*((A-1)+(A+1)*c),A*((A+1)+(A-1)*c-beta),(A+1)-(A-1)*c+beta,2*((A-1)-(A+1)*c),(A+1)-(A-1)*c-beta);
        }
    }
}
