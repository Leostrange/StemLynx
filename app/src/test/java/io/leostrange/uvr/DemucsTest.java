package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
public class DemucsTest {
    @Test public void crossfadePreservesConstant(){
        for(int i=0;i<100;i++)assertEquals(.3f,DemucsSeparator.blend(.3f,.3f,i,100),1e-6f);
    }
    @Test public void overlapCoversEveryFrame(){
        for(Separator.Quality q:Separator.Quality.values()){
            int n=DemucsSeparator.N,o=DemucsSeparator.overlap(q),h=n-o;
            assertTrue(o<=h);
            for(long frames:new long[]{1,h-o,h-o+1,h,n,n*3L+17}){
                if(frames<=0)continue;
                long end=0;
                for(long start=-o;start<frames;start+=h){
                    long a=Math.max(0,start),b=Math.min(start+h,frames);
                    if(b>a){assertEquals(end,a);end=b;}
                }
                assertEquals(frames,end);
            }
        }
    }
}
