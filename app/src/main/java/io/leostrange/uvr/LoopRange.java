package io.leostrange.uvr;
final class LoopRange {
    static final long MIN=11025;
    static boolean valid(long start,long end,long frames){return start>=0&&end<=frames&&end-start>=MIN;}
    static long limit(boolean enabled,long end,long frames){return enabled?Math.min(end,frames):frames;}
}
