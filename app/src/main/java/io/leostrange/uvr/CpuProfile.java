package io.leostrange.uvr;

/** Conservative automatic CPU profile; no SoC or GPU assumptions. */
final class CpuProfile {
    static final long GIB=1024L*1024*1024;
    static final String[] RESOURCES={"Автоматический","Экономный · 1 поток"};
    static final String[] DEMUCS_THREADS={"1","2","4","Автоматически"};
    static int displayedThreadIndex(int saved,boolean demucs){return demucs?(saved==5?3:Math.min(2,saved)):saved;}
    static int savedThreadIndex(int selected,boolean demucs){return demucs&&selected==3?5:selected;}
    static int choose(int requested,int processors,long available,boolean demucs){
        return choose(requested,processors,available,demucs,false);
    }
    static int choose(int requested,int processors,long available,boolean demucs,boolean lowMemory){
        int limit=Math.max(1,Math.min(demucs?4:8,processors));
        int preferred=requested>0?requested:lowMemory?1:available<3*GIB/2?1:available<4*GIB?2:4;
        return Math.max(1,Math.min(limit,preferred));
    }
    static int chooseResource(int requested,int processors,long available,boolean demucs,boolean lite,boolean lowMemory,int resource){
        if(resource==1)return 1;
        if(requested==0&&lite&&available<7*GIB/2)return 1;
        return choose(requested,processors,available,demucs,lowMemory);
    }
    /** Built-in two-stem MDX only. Four threads are a guarded trial, not an SoC speed guarantee. */
    static int chooseMdxDevice(int requested,int processors,long available,boolean lowMemory,int resource,int thermal,boolean powerSave){
        int baseline=chooseDevice(requested,processors,available,false,false,lowMemory,resource,thermal,powerSave);
        if(requested==0&&resource==0&&!lowMemory&&thermal>=0&&thermal<2&&!powerSave&&available>=9*GIB/4)
            return Math.max(baseline,Math.min(4,processors));
        return baseline;
    }
    static int chooseDevice(int requested,int processors,long available,boolean demucs,boolean lite,boolean lowMemory,int resource,int thermal,boolean powerSave){
        int threads=chooseResource(requested,processors,available,demucs,lite,lowMemory,resource);
        if(requested>0)return threads;
        if(thermal>=3)return 1;
        if(thermal>=2||powerSave)return Math.min(threads,2);
        return threads;
    }
}

