package io.leostrange.uvr;

import java.nio.*;

/** Reusable spectral input/output and optional first-pass prediction.
 * Owned by one sequential run; views are exact-size and never overlap. */
final class MdxWorkspace {
    final int maxValues;private final boolean denoise;
    private ByteBuffer input,output;private float[] first;
    MdxWorkspace(int maxValues,boolean denoise){
        if(maxValues<=0||maxValues>8_388_608)throw new IllegalArgumentException("Invalid MDX workspace");
        this.maxValues=maxValues;this.denoise=denoise;
    }
    private void check(int values){if(values<=0||values>maxValues)throw new IllegalArgumentException("Invalid workspace view");}
    private FloatBuffer view(ByteBuffer buffer,int values){ByteBuffer b=buffer.duplicate();b.clear();b.limit(values*4);return b.slice().order(ByteOrder.nativeOrder()).asFloatBuffer();}
    FloatBuffer input(int values){check(values);if(input==null)input=ByteBuffer.allocateDirect(maxValues*4).order(ByteOrder.nativeOrder());return view(input,values);}
    FloatBuffer output(int values){check(values);if(output==null)output=ByteBuffer.allocateDirect(maxValues*4).order(ByteOrder.nativeOrder());return view(output,values);}
    float[] first(int values){check(values);if(!denoise)return null;if(first==null)first=new float[maxValues];return first;}
    long allocatedBytes(){return (input==null?0:4L*maxValues)+(output==null?0:4L*maxValues)+(first==null?0:4L*maxValues);}
    static int values(ModelConfig cfg){return 4*cfg.freq*cfg.frames;}
    static int maxValues(ModelConfig[] configs){int max=0;for(ModelConfig cfg:configs)max=Math.max(max,values(cfg));return max;}
}
