package io.leostrange.uvr;

import java.io.IOException;

/** Deliberately narrow classic MDX contract; shape cannot identify FFT or stem. */
final class CustomMdx {
    static final long MAX_BYTES=256L*1024*1024,MIN_RAM=2L*1024*1024*1024;
    static final String[] STEMS={"Vocals","Instrumental","Bass","Drums","Other","Guitar","Piano"};
    static final class Shape {
        final int freq,frames;
        Shape(int f,int t){freq=f;frames=t;}
        int values(){return 4*freq*frames;}
        int minFft(){return Math.max(2048,2*(freq-1));}
    }
    static Shape shape(long[] input,long[] output,boolean floats)throws IOException{
        if(!floats||input==null||output==null||input.length!=4||output.length!=4
            ||!batch(input[0])||!batch(output[0])||input[1]!=4||output[1]!=4
            ||input[2]!=output[2]||input[3]!=output[3]
            ||input[2]<4||input[2]>8193||input[3]<16||input[3]>512
            ||4L*input[2]*input[3]>8388608)
            throw new IOException("Ожидается один float32 вход и выход [1,4,F,T] с фиксированными F/T");
        Shape s=new Shape((int)input[2],(int)input[3]);
        if(s.minFft()>16384||1024L*(s.frames-1)<=s.minFft())throw new IOException("Размеры спектра несовместимы с FFT MDX");
        return s;
    }
    private static boolean batch(long n){return n==1||n==-1;}
    static ModelConfig config(Shape s,int fft,float compensation,String stem){
        boolean known=false;for(String v:STEMS)if(v.equals(stem))known=true;
        if(!known||fft<s.minFft())throw new IllegalArgumentException("Укажите FFT и тип дорожки по параметрам модели");
        return new ModelConfig(fft,s.freq,s.frames,compensation,stem);
    }
    static String encode(ModelConfig c){return c.fft+","+c.freq+","+c.frames+","+c.compensation+","+c.stem;}
    static ModelConfig decode(String raw){
        try{
            String[] a=raw.split(",",-1);if(a.length!=5)return null;
            int fft=Integer.parseInt(a[0]),f=Integer.parseInt(a[1]),t=Integer.parseInt(a[2]);
            Shape shape=shape(new long[]{1,4,f,t},new long[]{1,4,f,t},true);
            return config(shape,fft,Float.parseFloat(a[3]),a[4]);
        }catch(Exception e){return null;}
    }
    static boolean ram(long available,boolean low){return available>=MIN_RAM&&!low;}
}
