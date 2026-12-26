package io.leostrange.uvr;

/** Two optional bell filters per stem. Indices keep UI, storage and DSP identical. */
final class ParametricEq {
    static final int STRIDE=6;
    static final int[] FREQUENCIES={80,125,200,315,500,800,1250,2000,3150,5000,8000,12500};
    static final float[] Q={.5f,.8f,1.2f,2,4,8};
    static float[] defaults(int tracks){
        float[] p=new float[tracks*STRIDE];
        for(int i=0;i<tracks;i++){p[i*STRIDE+1]=4;p[i*STRIDE+2]=1;p[i*STRIDE+4]=8;p[i*STRIDE+5]=1;}return p;
    }
    static void validate(float[] p,int tracks){
        if(p==null||p.length!=tracks*STRIDE)throw new IllegalArgumentException("Invalid parametric EQ");
        for(int i=0;i<p.length;i++){
            float v=p[i];int kind=i%3,max=kind==1?FREQUENCIES.length-1:Q.length-1;
            if(!Float.isFinite(v)||(kind==0?(v< -12||v>12):(v<0||v>max||v!=(int)v)))throw new IllegalArgumentException("Invalid EQ parameter");
        }
    }
    static boolean active(float[] p){for(int i=0;i<p.length;i+=3)if(p[i]!=0)return true;return false;}
}
