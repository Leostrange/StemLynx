package io.leostrange.uvr;

import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class MdxWorkspaceTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    @Test public void exactViewsReuseAndSeparateInputOutput(){
        MdxWorkspace w=new MdxWorkspace(1024,true);assertEquals(0,w.allocatedBytes());
        FloatBuffer a=w.input(1024),b=w.output(1024);assertTrue(a.isDirect());assertTrue(b.isDirect());a.put(4,17);b.put(4,31);
        float[] first=w.first(1024);first[7]=19;assertEquals(12288,w.allocatedBytes());
        FloatBuffer smallA=w.input(128),smallB=w.output(128);assertEquals(128,smallA.capacity());assertEquals(128,smallB.capacity());
        assertEquals(17,smallA.get(4),0);assertEquals(31,smallB.get(4),0);assertSame(first,w.first(128));assertEquals(19,w.first(128)[7],0);
        smallA.put(4,55);assertEquals(55,a.get(4),0);assertEquals(31,b.get(4),0);assertEquals(12288,w.allocatedBytes());
    }
    @Test public void noPhaseBufferWhenDisabled(){
        MdxWorkspace w=new MdxWorkspace(100,false);w.input(100);w.output(50);assertNull(w.first(50));assertEquals(800,w.allocatedBytes());
        try{w.input(101);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void kitCapacityUsesLargestNotSum(){
        ModelConfig[] configs={new ModelConfig(6144,2048,256,1.035f,"Vocals"),new ModelConfig(16384,2048,256,1.035f,"Bass"),new ModelConfig(4096,2048,128,1.035f,"Drums")};
        assertEquals(2097152,MdxWorkspace.maxValues(configs));MdxWorkspace w=new MdxWorkspace(MdxWorkspace.maxValues(configs),true);
        for(ModelConfig c:configs){int n=MdxWorkspace.values(c);assertEquals(n,w.input(n).capacity());assertEquals(n,w.output(n).capacity());w.first(n);}
        assertEquals(25165824,w.allocatedBytes());
    }
    @Test public void overlapMatchesPreviousShiftAccumulateBitForBit(){
        Random random=new Random(7619);
        for(int chunk:new int[]{1024,4096})for(Separator.Quality q:Separator.Quality.values()){
            int step=q.step(chunk);MdxOverlap compact=new MdxOverlap(chunk,step);float[][] sum=new float[2][chunk],stem=new float[2][chunk];float[] weights=new float[chunk];
            for(int win=0;win<9;win++){
                for(int i=0;i<chunk;i++){
                    float w=MdxWindows.weight(i,chunk);weights[i]+=w;
                    for(int c=0;c<2;c++){stem[c][i]=i%31==0?-0f:(random.nextFloat()-.5f)*4;sum[c][i]+=stem[c][i]*w;}
                }
                for(int i=0;i<chunk;i++)for(int c=0;c<2;c++)assertEquals(Float.floatToIntBits(sum[c][i]/Math.max(1e-8f,weights[i])),Float.floatToIntBits(compact.sample(stem,c,i)));
                compact.advance(stem);Separator.shift(sum[0],step);Separator.shift(sum[1],step);Separator.shift(weights,step);
            }
            assertTrue(compact.bytes()<16L*chunk);
        }
    }
    @Test public void boundedReaderMultipleBlocksAndPadding()throws Exception{
        int frames=MdxPcmReader.BLOCK_FRAMES+208;File f=temp.newFile();
        try(DataOutputStream out=new DataOutputStream(new FileOutputStream(f))){for(int i=0;i<frames;i++){out.writeInt(Integer.reverseBytes(Float.floatToIntBits(i/32768f)));out.writeInt(Integer.reverseBytes(Float.floatToIntBits(-i/16384f)));}}
        float[][] mix=new float[2][frames+20];Arrays.fill(mix[0],1);Arrays.fill(mix[1],1);
        try(RandomAccessFile r=new RandomAccessFile(f,"r")){new MdxPcmReader().read(r,5,frames-7,10,mix,new AtomicBoolean());}
        for(int i=0;i<mix[0].length;i++){float l=i>=10&&i<frames+3?(i-5)/32768f:0,r=i>=10&&i<frames+3?-(i-5)/16384f:0;assertEquals(l,mix[0][i],0);assertEquals(r,mix[1][i],0);}
    }
    @Test public void readerHonorsCancellation()throws Exception{
        File f=temp.newFile();
        try(RandomAccessFile r=new RandomAccessFile(f,"r")){try{new MdxPcmReader().read(r,0,1,0,new float[2][1],new AtomicBoolean(true));fail();}catch(InterruptedIOException expected){}}
    }
    @Test public void radixTwoDoesNotAllocateBluesteinTables(){
        ComplexFft fast=new ComplexFft(4096),bluestein=new ComplexFft(6144);
        assertEquals(0,fast.br.length);assertEquals(0,fast.cr.length);assertTrue(bluestein.br.length>0);assertEquals(6144,bluestein.cr.length);
    }
}
