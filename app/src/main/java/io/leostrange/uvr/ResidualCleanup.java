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
    /** Stereo-linked blockwise residual correction. Bound removed energy and reject poorly
     * aligned predictions; no claim that correlation proves a vocal component. */
    static void applyAdaptive(float[][] mix,float[][] primary,float[][] secondary,int from,int until,float gain,boolean vocals){
        final int block=882;double previous=0;
        for(int start=from;start<until;start+=block){
            int end=Math.min(until,start+block);double energy=0,deltaEnergy=0,dot=0;
            for(int c=0;c<2;c++)for(int i=start;i<end;i++){
                double p=primary[c][i],s=secondary[c][i],m=mix[c][i];
                if(!Double.isFinite(p)||!Double.isFinite(s)||!Double.isFinite(m))continue;
                double inst=vocals?m-p*gain:p*gain,removed=(vocals?s:p-s)*gain;
                energy+=inst*inst;deltaEnergy+=removed*removed;dot+=inst*removed;
            }
            double target=0;
            if(energy>1e-12&&deltaEnergy>1e-12){
                double correlation=dot/Math.sqrt(energy*deltaEnergy);
                double confidence=Math.max(0,Math.min(1,(correlation-.05)/.30));
                target=Mode.ADAPTIVE.strength*confidence*Math.min(1,.6*Math.sqrt(energy/deltaEnergy));
            }
            // Ease in on rising confidence; a decrease is immediate to honor energy limit.
            double begin=Math.min(previous,target),limit=3*Math.sqrt(energy/Math.max(1,2*(end-start)));
            for(int i=start;i<end;i++){
                double strength=begin+(target-begin)*(i-start+1)/(end-start);
                for(int c=0;c<2;c++){
                    float p=primary[c][i],s=secondary[c][i];if(!Float.isFinite(p)||!Float.isFinite(s))continue;
                    double delta=(vocals?s:s-p)*strength;
                    delta=Math.max(-limit/gain,Math.min(limit/gain,delta));
                    float next=(float)(p+delta);if(Float.isFinite(next))primary[c][i]=next;
                }
            }
            previous=target;
        }
    }
}
