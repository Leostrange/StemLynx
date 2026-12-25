package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Random;
public class SpectralTest {
    @Test public void spectrumRoundTrip() {
        Spectral s=new Spectral(4096,2049,8);
        float[][] source=new float[2][s.chunk];Random random=new Random(31);
        for(int c=0;c<2;c++)for(int i=0;i<s.chunk;i++)source[c][i]=random.nextFloat()*2-1;
        float[][] re=s.inverse(s.forward(source,false));
        double max=0;
        for(int c=0;c<2;c++)for(int i=0;i<s.chunk;i++)max=Math.max(max,Math.abs(source[c][i]-re[c][i]));
        assertTrue("Round trip error "+max,max<0.0001);
    }
    @Test public void nonPowerOfTwoRoundTrip(){
        Spectral s=new Spectral(6144,3073,8);float[][] in=new float[2][s.chunk];
        for(int i=0;i<s.chunk;i++){in[0][i]=(float)Math.sin(i*.12);in[1][i]=(float)Math.cos(i*.17);}
        float[][] re=s.inverse(s.forward(in,false));
        for(int c=0;c<2;c++)for(int i=0;i<s.chunk;i++) assertEquals(in[c][i],re[c][i],0.0001);
    }
    @Test public void reflectEdges(){assertEquals(1,Spectral.reflect(-1,5));assertEquals(3,Spectral.reflect(5,5));}
}
