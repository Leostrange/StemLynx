package io.leostrange.uvr;

/** Optional secondary MDX pass, transferring the correction between the two stems.
 * Buffers hold unscaled model predictions; final compensation is applied once at output. */
final class ResidualCleanup {
    enum Mode {
        OFF(0f), GENTLE(.35f), STRONG(.70f);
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
}
