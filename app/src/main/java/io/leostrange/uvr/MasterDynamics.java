package io.leostrange.uvr;

/** Stereo-linked compressor and sample-peak limiter; no look-ahead or added latency. */
final class MasterDynamics {
    static final int OFF=0,SOFT=1,MEDIUM=2,STRONG=3;
    static final double CEILING=32767*Math.pow(10,-1/20d);
    private static final double ATTACK=Math.exp(-1/(44100*.010)),RELEASE=Math.exp(-1/(44100*.120)),LIMIT_RELEASE=Math.exp(-1/(44100*.080));
    private final double[] threshold={0,32768*Math.pow(10,-12/20d),32768*Math.pow(10,-18/20d),32768*Math.pow(10,-24/20d)};
    private final double[] exponent={0,.5,2/3d,.75};
    private double compGain=1,limitGain=1;
    private int mode;private boolean limiter;
    static void validate(int mode){if(mode<OFF||mode>STRONG)throw new IllegalArgumentException("Invalid compressor mode");}
    void configure(int mode,boolean limiter){
        validate(mode);
        if(this.mode!=mode)compGain=1;if(this.limiter!=limiter)limitGain=1;
        this.mode=mode;this.limiter=limiter;
    }
    void reset(){compGain=limitGain=1;}
    double gain(double peak){
        if(mode!=OFF){
            double target=peak>threshold[mode]?Math.pow(threshold[mode]/peak,exponent[mode]):1;
            double coeff=target<compGain?ATTACK:RELEASE;
            compGain=target+coeff*(compGain-target);
        }
        if(limiter){
            double compressed=peak*compGain, target=compressed>CEILING?CEILING/compressed:1;
            limitGain=target<limitGain?target:target+LIMIT_RELEASE*(limitGain-target);
        }
        return compGain*limitGain;
    }
}
