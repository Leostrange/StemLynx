package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
public class WindowTest {
    @Test public void initialAndFinalSamplesHaveWeight(){
        for(Separator.Quality quality:Separator.Quality.values()){
            int chunk=1024,step=quality.step(chunk),prefix=quality.prefix(chunk);
            for(int len:new int[]{1,17,511,1024,1733,2899}){
                float[] weights=new float[len];
                for(int start=-prefix;start<len;start+=step)for(int i=0;i<chunk;i++){
                    int p=start+i;if(p>=0&&p<len)weights[p]+=(float)(.5-.5*Math.cos(2*Math.PI*i/(chunk-1)));
                }
                for(float w:weights)assertTrue("uncovered edge: "+w,w>.1f);
            }
        }
        assertTrue(Separator.Quality.HIGH.denoise);
    }
}
