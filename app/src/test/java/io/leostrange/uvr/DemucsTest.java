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
            for(long frames:new long[]{1,h-o,h-o+1,h,n,n+1,n*3L+17,44100L*3600}){
                if(frames<=0)continue;
                DemucsWindows plan=new DemucsWindows(n,o,frames);
                long end=0;
                for(long i=0;i<plan.count;i++){
                    long a=plan.start(i)+plan.from(i),b=plan.start(i)+plan.until(i);
                    assertEquals(end,a);assertTrue(b>a);assertTrue(b<=frames);end=b;
                    assertTrue(plan.from(i)>=0);assertTrue(plan.until(i)<=n);
                }
                assertEquals(frames,end);
                if(frames<=n)assertEquals(1,plan.count);
                if(plan.count>1)assertTrue(plan.start(plan.count-2)+n<frames);
            }
        }
    }
    @Test public void centeredShortWindow(){
        DemucsWindows p=new DemucsWindows(100,50,20);
        assertEquals(-40,p.first);assertEquals(40,p.from(0));assertEquals(60,p.until(0));
    }
    @Test public void pinnedBufferIsDirect(){assertTrue(DemucsSeparator.direct(10).isDirect());}
}
