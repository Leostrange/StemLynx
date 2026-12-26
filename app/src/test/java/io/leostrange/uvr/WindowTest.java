package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
public class WindowTest {
    @Test public void initialAndFinalSamplesHaveWeightAndExactlyOnceOutput(){
        for(Separator.Quality quality:Separator.Quality.values()){
            int chunk=1024,step=quality.step(chunk);
            for(int len:new int[]{1,17,511,step-1,step,step+1,1024,1733,2899,8193}){
                MdxWindows plan=new MdxWindows(chunk,step,len);
                float[] weights=new float[len];int[] writes=new int[len];
                for(long index=0;index<plan.count;index++){
                    long start=plan.start(index);
                    for(int i=0;i<chunk;i++){long pos=start+i;if(pos>=0&&pos<len)weights[(int)pos]+=MdxWindows.weight(i,chunk);}
                    for(int i=plan.from(index);i<plan.until(index);i++)writes[(int)(start+i)]++;
                }
                for(int pos=0;pos<len;pos++){assertTrue("uncovered edge: "+weights[pos],weights[pos]>.1f);assertEquals(1,writes[pos]);}
                assertEquals((len+step-1)/step,plan.count);
            }
        }
        assertTrue(Separator.Quality.HIGH.denoise);
    }
    @Test public void shortSamplesAreCentered(){
        MdxWindows p=new MdxWindows(1024,512,100);
        assertEquals(1,p.count);assertEquals(-462,p.first);assertEquals(462,p.from(0));assertEquals(562,p.until(0));
    }
}
