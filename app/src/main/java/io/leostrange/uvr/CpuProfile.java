package io.leostrange.uvr;

/** Conservative automatic CPU profile; no SoC or GPU assumptions. */
final class CpuProfile {
    static final long GIB=1024L*1024*1024;
    static int choose(int requested,int processors,long available,boolean demucs){
        int limit=Math.max(1,Math.min(demucs?4:8,processors));
        int preferred=requested>0?requested:available<3*GIB/2?1:available<4*GIB?2:4;
        return Math.max(1,Math.min(limit,preferred));
    }
}
