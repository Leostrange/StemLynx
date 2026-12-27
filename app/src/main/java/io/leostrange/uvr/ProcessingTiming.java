package io.leostrange.uvr;

/** Distinguishes elapsed deep sleep from delayed scheduling; neither proves an OEM kill. */
final class ProcessingTiming {
    static final long HEARTBEAT_MS=2000, GAP_MS=60000;
    private ProcessingTiming(){}
    static boolean isGap(long elapsedMs){return elapsedMs>GAP_MS;}
    static long sleepMs(long elapsedMs,long uptimeMs){return Math.max(0,elapsedMs-Math.max(0,uptimeMs));}
    static long delayedMs(long uptimeMs){return Math.max(0,uptimeMs-HEARTBEAT_MS);}
}
