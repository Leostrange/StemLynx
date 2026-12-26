package io.leostrange.uvr;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import static org.junit.Assert.*;

public class MixerPresetTest{
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    @Test public void roundTripAndClampPosition()throws Exception{
        File dir=temp.newFolder();MixerPreset.write(dir,new MixerPreset(new float[]{.25f,1},new boolean[]{true,false},new boolean[]{false,true},150));
        MixerPreset p=MixerPreset.read(dir,2,100);assertArrayEquals(new float[]{.25f,1},p.volumes,0);assertArrayEquals(new boolean[]{true,false},p.mute);assertArrayEquals(new boolean[]{false,true},p.solo);assertEquals(100,p.position);
        assertFalse(new File(dir,MixerPreset.NAME+".tmp").exists());
    }
    @Test public void invalidPresetUsesDefaults()throws Exception{
        File dir=temp.newFolder();try(FileOutputStream out=new FileOutputStream(new File(dir,MixerPreset.NAME))){out.write(new byte[28]);}
        MixerPreset p=MixerPreset.read(dir,2,100);assertArrayEquals(new float[]{1,1},p.volumes,0);assertEquals(0,p.position);
    }
    @Test public void rejectsBadGainWithoutOverwriting()throws Exception{
        File dir=temp.newFolder();MixerPreset.write(dir,MixerPreset.defaults(2));
        try{MixerPreset.write(dir,new MixerPreset(new float[]{Float.NaN,1},new boolean[2],new boolean[2],0));fail();}catch(IOException expected){}
        assertArrayEquals(new float[]{1,1},MixerPreset.read(dir,2,100).volumes,0);
    }
    @Test public void separateStateAndCompareClock()throws Exception{
        File a=temp.newFolder(),b=temp.newFolder();File[] af={new File(a,"stem0.wav"),new File(a,"stem1.wav")},bf={new File(b,"stem0.wav"),new File(b,"stem1.wav")};
        try(RandomAccessFile r=new RandomAccessFile(new File(a,ReferenceWave.NAME),"rw")){Wav.header(r,400);r.setLength(444);}
        JobStore.Result ar=new JobStore.Result("a","A",new String[]{"V","I"},af,100),br=new JobStore.Result("b","B",new String[]{"V","I"},bf,100);
        MixerState state=new MixerState();state.select(ar);state.volume(0,.35f);state.toggleMute(1);state.seek(42);
        long before=state.snapshot().revision;state.compare(true);assertTrue(state.snapshot().original);assertEquals(42,state.snapshot().position);assertTrue(state.snapshot().revision>before);
        state.select(br);assertFalse(state.snapshot().referenceAvailable);state.compare(true);assertFalse(state.snapshot().original);assertEquals(1,state.snapshot().volumes[0],0);
        state.select(ar);assertEquals(.35f,state.snapshot().volumes[0],0);assertTrue(state.snapshot().mute[1]);assertEquals(42,state.snapshot().position);assertFalse(state.snapshot().original);
    }
}
