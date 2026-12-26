package io.leostrange.uvr;

/** Optional secondary MDX pass, transferring the correction between the two stems.
 * Buffers hold unscaled model predictions; final compensation is applied once at output. */
final class ResidualCleanup {
    enum Mode {
        OFF(0f), GENTLE(.35f), STRONG(.70f), ADAPTIVE(.55f);
        final float strength;Mode(float strength){this.strength=strength;}
        static Mode at(int index){return index>=0&&index<values().length?values()[index]:OFF;}
    }
    static boolean supports(String stem){return "Vocals".equalsIgnoreCase(stem)||"Instrumental".equalsIgnoreCase(stem);}
    static Mode effective(Mode requested,String stem){return requested!=null&&supports(stem)?requested:Mode.OFF;}
    /** Build the first-pass instrumental estimate, preserving zero padding. */
    static boolean prepare(float[][] mix,float[][] primary,float[][] scratch,int from,int until,float gain,boolean vocals){
        boolean audible=false;
        for(int c=0;c<2;c++)for(int i=0;i<scratch[c].length;i++){
            float v=0;
            if(i>=from&&i<until){float p=primary[c][i]*gain;v=vocals?mix[c][i]-p:p;}
            scratch[c][i]=v;
            if(Math.abs(v)>1e-8f)audible=true;
        }
        return audible;
    }
    /** For vocals models, move newly predicted vocal into the vocal stem.
     * For instrumental models, interpolate the initial and re-filtered instrumental. */
    static void apply(float[][] primary,float[][] secondary,float strength,boolean vocals){
        for(int c=0;c<2;c++)for(int i=0;i<primary[c].length;i++){
            float p=primary[c][i],s=secondary[c][i];
            // Ignore non-finite secondary predictions instead of contaminating a valid first result.
            if(!Float.isFinite(s))continue;
            float next=p+strength*(vocals?s:s-p);
            if(Float.isFinite(next))primary[c][i]=next;
        }
    }
    /** Stereo-linked 20 ms correction with bounded look-ahead. Each segment starts
     * and ends at the lower adjacent confidence, avoiding discontinuities when
     * confidence drops. No track-sized buffers or extra model inference. */
    static void applyAdaptive(float[][] mix,float[][] primary,float[][] secondary,int from,int until,float gain,boolean vocals){
        if(from>=until||!(gain>0)||!Float.isFinite(gain))return;
        final int block=882;
        int end=Math.min(until,from+block);
        double current=target(mix,primary,secondary,from,end,gain,vocals),previous=current;
        for(int start=from;start<until;start=end){
            end=Math.min(until,start+block);
            int nextEnd=Math.min(until,end+block);
            // The future target must be measured before modifying either block.
            double next=end<until?target(mix,primary,secondary,end,nextEnd,gain,vocals):current;
            double begin=Math.min(previous,current),finish=Math.min(current,next);
            int n=end-start;
            for(int i=start;i<end;i++){
                // Smoothstep ramps cover the first/last half. Endpoints are
                // shared exactly by adjacent blocks and never exceed local cap.
                double phase=n==1?.5:(double)(i-start)/(n-1);
                double strength=phase<.5
                    ?begin+(current-begin)*ramp(phase*2)
                    :finish+(current-finish)*ramp((1-phase)*2);
                // A single-sample tail must also honor both boundaries.
                if(n==1)strength=Math.min(begin,finish);
                float left=primary[0][i],right=primary[1][i],sl=secondary[0][i],sr=secondary[1][i];
                if(!Float.isFinite(left)||!Float.isFinite(right)||!Float.isFinite(sl)||!Float.isFinite(sr)
                    ||!Float.isFinite(mix[0][i])||!Float.isFinite(mix[1][i]))continue;
                float l=(float)(left+strength*(vocals?sl:(double)sl-left));
                float r=(float)(right+strength*(vocals?sr:(double)sr-right));
                if(Float.isFinite(l)&&Float.isFinite(r)){primary[0][i]=l;primary[1][i]=r;}
            }
            previous=current;current=next;
        }
    }
    private static double ramp(double x){return x*x*(3-2*x);}
    private static double target(float[][] mix,float[][] primary,float[][] secondary,int from,int until,float gain,boolean vocals){
        double energy=0,deltaEnergy=0,dot=0,peak=0;int samples=0;
        for(int i=from;i<until;i++){
            if(!Float.isFinite(primary[0][i])||!Float.isFinite(primary[1][i])
                ||!Float.isFinite(secondary[0][i])||!Float.isFinite(secondary[1][i])
                ||!Float.isFinite(mix[0][i])||!Float.isFinite(mix[1][i]))continue;
            for(int c=0;c<2;c++){
                double p=primary[c][i],s=secondary[c][i],m=mix[c][i];
                double inst=vocals?m-p*gain:p*gain,removed=(vocals?s:p-s)*gain;
                energy+=inst*inst;deltaEnergy+=removed*removed;dot+=inst*removed;
                peak=Math.max(peak,Math.abs(removed));samples++;
            }
        }
        // Per-sample energy threshold: short final blocks and quiet audio
        // receive the same criterion as full blocks.
        if(samples==0||energy<=1e-15*samples||deltaEnergy<=1e-15*samples||dot<=0)return 0;
        double correlation=dot/Math.sqrt(energy*deltaEnergy);
        double confidence=Math.max(0,Math.min(1,(correlation-.05)/.30));
        double strength=Mode.ADAPTIVE.strength*confidence*Math.min(1,.6*Math.sqrt(energy/deltaEnergy));
        // A shared scalar rather than independent hard clips preserves the
        // correction waveform and stereo image, including isolated peaks.
        return Math.min(strength,Math.min(dot/deltaEnergy,3*Math.sqrt(energy/samples)/peak));
    }
}
