package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.IOException;
import java.nio.ByteOrder;

public class TensorArenaTest {
    @Test public void deadSlotReusedWithoutOverwritingLiveInput()throws Exception{
        try(TensorArena a=new TensorArena(80)){
            TensorArena.Lease mix=a.acquire("mix",16),stage0=a.acquire("0:a",32);mix.data.putInt(0,1234);stage0.data.putInt(0,2345);
            TensorArena.Lease stage1=a.acquire("1:b",24);assertEquals(72,a.allocated());stage1.data.putInt(0,3456);assertEquals(2345,stage0.data.getInt(0));stage0.close();
            TensorArena.Lease stage2=a.acquire("2:c",28);assertEquals(72,a.allocated());assertEquals(28,stage2.data.capacity());assertEquals(ByteOrder.nativeOrder(),stage2.data.order());stage2.data.putInt(0,4567);assertEquals(3456,stage1.data.getInt(0));assertEquals(1234,mix.data.getInt(0));assertEquals(72,a.peakLive());
            stage1.close();stage2.close();mix.close();
        }
    }
    @Test public void stableSlotsAcrossWindows()throws Exception{
        try(TensorArena a=new TensorArena(128)){
            long bytes=0;
            for(int i=0;i<5;i++){
                try(TensorArena.Lease x=a.acquire("0:x",40);TensorArena.Lease y=a.acquire("1:y",32)){
                    assertEquals(72,a.allocated());
                }
                try(TensorArena.Lease z=a.acquire("2:z",24)){assertEquals(24,z.data.capacity());}
                if(i==0)bytes=a.allocated();else assertEquals(bytes,a.allocated());
            }
        }
    }
    @Test public void rejectsLiveAliasSizeChangeAndLimit()throws Exception{
        try(TensorArena a=new TensorArena(64)){
            TensorArena.Lease x=a.acquire("x",48);
            try{a.acquire("x",48);fail();}catch(IOException expected){}
            try{a.acquire("y",20);fail();}catch(IOException expected){}
            x.close();x.close();
            try{a.acquire("x",32);fail();}catch(IOException expected){}
            try(TensorArena.Lease y=a.acquire("y",20)){assertEquals(48,a.allocated());}
        }
    }
}
