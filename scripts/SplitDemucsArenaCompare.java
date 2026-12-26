package io.leostrange.uvr;
import java.io.*;
import java.nio.*;
import java.util.concurrent.atomic.AtomicBoolean;
/** Desktop regression harness. Compile alongside Build 25 SplitDemucsEngine renamed
 * LegacySplitDemucsEngine and use the pinned nine model parts. Synthetic PCM only. */
public class SplitDemucsArenaCompare{
    static void fill(FloatBuffer mix){int n=DemucsSeparator.N;for(int i=0;i<n;i++){float v=(float)(.05*Math.sin(i*.15)+.025*Math.sin(i*.31));mix.put(i,v);mix.put(n+i,v*.8f);}}
    static int[] bits(FloatBuffer b){int[] result=new int[b.capacity()];double energy=0;for(int i=0;i<result.length;i++){float v=b.get(i);if(!Float.isFinite(v))throw new AssertionError("Nonfinite");result[i]=Float.floatToIntBits(v);energy+=Math.abs(v);}if(energy<=0)throw new AssertionError("Zero energy");return result;}
    public static void main(String[] args)throws Exception{
        File model=new File(args[0]);AtomicBoolean stop=new AtomicBoolean();SplitDemucsModel.verify(model,stop);System.out.println("Hashes verified");int[] baseline;long previous;
        try(LegacySplitDemucsEngine old=new LegacySplitDemucsEngine(model,1)){fill(old.mix);baseline=bits(old.run(stop,s->System.out.println("legacy stage "+s)));previous=old.buffers();System.out.println("legacy pinned bytes="+previous);}
        try(SplitDemucsEngine current=new SplitDemucsEngine(model,1)){
            long first=0;for(int i=0;i<2;i++){fill(current.mix);int[] actual=bits(current.run(stop,s->System.out.println("arena stage "+s)));
                if(!java.util.Arrays.equals(baseline,actual))throw new AssertionError("Output differs");
                if(i==0){first=current.buffers();if(first>previous)throw new AssertionError("Arena grew");}else if(first!=current.buffers())throw new AssertionError("Arena grew between windows");
                System.out.println("window "+i+" exact; arena bytes="+current.buffers()+" peak="+current.peakLiveBuffers());}
            System.out.println("PASS: baseline="+previous+" arena="+first+" saved="+(previous-first));
        }
    }
}
