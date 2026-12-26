package io.leostrange.uvr;

/** Conservative automatic CPU profile; no SoC or GPU assumptions. */
final class CpuProfile {
    static final long GIB=1024L*1024*1024;
    static final String[] DEMUCS_THREADS={"1","2","4","Автоматически"};
    static int displayedThreadIndex(int saved,boolean demucs){return demucs?(saved==5?3:Math.min(2,saved)):saved;}
    static int savedThreadIndex(int selected,boolean demucs){return demucs&&selected==3?5:selected;}
    static int choose(int requested,int processors,long available,boolean demucs){
        int limit=Math.max(1,Math.min(demucs?4:8,processors));
        int preferred=requested>0?requested:available<3*GIB/2?1:available<4*GIB?2:4;
        return Math.max(1,Math.min(limit,preferred));
    }
}
