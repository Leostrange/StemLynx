package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
public class ComplexFftTest {
    @Test public void agreesWithDirectDft(){
        for(int size:new int[]{7,8,15,16,30}){
            float[] z=new float[2*size],orig;
            for(int j=0;j<size;j++){z[2*j]=(float)Math.sin(.47*j);z[2*j+1]=(float)Math.cos(.23*j);}
            orig=z.clone();ComplexFft fft=new ComplexFft(size);fft.complexForward(z);
            for(int k=0;k<size;k++){double r=0,v=0;for(int j=0;j<size;j++){double a=-2*Math.PI*k*j/size;r+=orig[2*j]*Math.cos(a)-orig[2*j+1]*Math.sin(a);v+=orig[2*j]*Math.sin(a)+orig[2*j+1]*Math.cos(a);}assertEquals(r,z[2*k],.0001);assertEquals(v,z[2*k+1],.0001);}
            fft.complexInverse(z,true);for(int i=0;i<z.length;i++)assertEquals(orig[i],z[i],.0001);
        }
    }
}
