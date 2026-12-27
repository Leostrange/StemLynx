package io.leostrange.uvr;

/** Distinguishes elapsed deep sleep from delayed scheduling; neither proves an OEM kill. */
final class ProcessingTiming {
    static final long HEARTBEAT_MS=2000, GAP_MS=60000;
    private ProcessingTiming(){}
    /** Wall-clock gaps and little process CPU time invalidate a sample, not the job. */
    static boolean usableFragment(long wall,long uptime,long cpu,boolean heartbeatGap){
        return wall>0&&!heartbeatGap&&sleepMs(wall,uptime)<GAP_MS&&cpu>=wall/2.0;
    }
    static final class Eta {
        private final long[] recent=new long[7];
        private int size,next;
        void record(long millis,boolean usable){
            if(!usable||millis<=0)return;
            recent[next]=millis;next=(next+1)%recent.length;size=Math.min(recent.length,size+1);
        }
        long remainingSeconds(long fragments){
            if(fragments<=0)return 0;
            if(size<2)return -1;
            long[] sorted=java.util.Arrays.copyOf(recent,size);
            java.util.Arrays.sort(sorted);
            double median=size%2==1?sorted[size/2]:(sorted[size/2-1]/2.0+sorted[size/2]/2.0);
            return Math.round(median*fragments/1000.0);
        }
    }
    static boolean isGap(long elapsedMs){return elapsedMs>GAP_MS;}
    static long sleepMs(long elapsedMs,long uptimeMs){return Math.max(0,elapsedMs-Math.max(0,uptimeMs));}
    static long delayedMs(long uptimeMs){return Math.max(0,uptimeMs-HEARTBEAT_MS);}
}
