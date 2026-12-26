package io.leostrange.uvr;

/** Export bounds are frame-exact and end-exclusive. */
final class MixRange {
    final long start,end,total;final boolean normalize;
    MixRange(long start,long end,long total,boolean normalize){
        if(!ResultHistory.validFrames(total)||start<0||end>total||end<=start)throw new IllegalArgumentException("Invalid export bounds");
        this.start=start;this.end=end;this.total=total;this.normalize=normalize;
    }
    static MixRange full(long frames){return new MixRange(0,frames,frames,false);}
    long frames(){return end-start;}
    boolean fragment(){return start!=0||end!=total;}
    static double normalizationGain(double peak){
        if(!Double.isFinite(peak)||peak<=0)return 1;
        return Math.min(Math.pow(10,12/20d),32767*Math.pow(10,-1/20d)/peak);
    }
}
