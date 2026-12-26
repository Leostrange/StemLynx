package io.leostrange.uvr;

/** Sample peak before PCM saturation; short hold/decay, latched clipped count. */
final class PeakMeter {
    private double peak;private long updated,clipped;
    void update(double samples,int clipped,long now){
        peak=Math.max(level(now),Math.max(0,samples)/32768d);updated=now;this.clipped+=Math.max(0,clipped);
    }
    double level(long now){return peak*Math.exp(-Math.max(0,now-updated)/1e9*2.5);}
    long clipped(){return clipped;}
    void clear(){peak=0;updated=0;clipped=0;}
    static double db(double level){return level<=0?-60:Math.max(-60,20*Math.log10(level));}
}
