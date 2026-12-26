package io.leostrange.uvr;
/** Shared preflight policy: free RAM is distinct from weight file size. */
final class ModelRequirements {
    static final long DEMUCS_MIN_AVAILABLE=4L*1024*1024*1024;
    static final long SPLIT_DEMUCS_MIN_AVAILABLE=2L*1024*1024*1024;
    static boolean demucsAvailable(long available){return available>=DEMUCS_MIN_AVAILABLE;}
    static boolean splitDemucsAvailable(long available){return available>=SPLIT_DEMUCS_MIN_AVAILABLE;}
    static boolean demucsAvailable(long available,boolean low){return !low&&demucsAvailable(available);}
    static boolean splitDemucsAvailable(long available,boolean low){return !low&&splitDemucsAvailable(available);}
    // Desktop Linux x86_64, ORT 1.20, FAST, 2 CPU threads; peak RSS, not an Android minimum.
    static int referencePeakKiB(String id){
        switch(id){
            case "53c4baf4d12c3e6c3831bb8f5b532b93":return 1341592;
            case "55657dd70583b0fedfba5f67df11d711":return 1340228;
            case "cb790d0c913647ced70fc6b38f5bea1a":return 1133296;
            case "77d07b2667ddf05b9e3175941b4454a0":return 1342268;
            case "970b3f9492014d18fefeedfe4773cb42":return 1337660;
            case "1d64a6d2c30f709b8c9b4ce1366d96ee":return 930800;
            case "6b31de20e84392859a3d09d43f089515":return 657052;
            case "c3b29bdce8c4fa17ec609e16220330ab":return 656704;
            case "4910e7827f335048bdac11fa967772f9":return 365072;
            case "65ab5919372a128e4167f5e01a8fda85":return 655056;
            default:return 0;
        }
    }
    static final int KIT_PEAK_KIB=725288, DEMUCS_PEAK_KIB=4782640;
    static long downloadSpace(long bytes){return bytes<=0?0:bytes>Long.MAX_VALUE-16L*1024*1024?Long.MAX_VALUE:bytes+16L*1024*1024;}
    static long outputBytes(long frames,int stems,boolean kit){return stems*(44L+frames*4L)+(kit?24L*frames:0L);}
}
