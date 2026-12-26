package io.leostrange.uvr;

import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import java.io.File;
import java.util.Arrays;

public class SpectrumTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private short[] tone(int bin,double amplitude,int rightSign){
        short[] pcm=new short[SpectrumMonitor.SAMPLES];
        for(int i=0;i<SpectrumAnalyzer.N;i++){short value=(short)Math.round(32767*amplitude*Math.sin(2*Math.PI*bin*i/SpectrumAnalyzer.N));pcm[i*2]=value;pcm[i*2+1]=(short)(rightSign*value);}return pcm;
    }
    private int peak(float[] db){int k=0;for(int i=1;i<db.length;i++)if(db[i]>db[k])k=i;return k;}
    @Test public void toneMapsToCorrectLogBandAndLevel(){
        SpectrumAnalyzer spectrum=new SpectrumAnalyzer();float[] db=new float[SpectrumAnalyzer.BANDS];int bin=96;
        spectrum.analyze(tone(bin,.5,1),db);int expected=SpectrumAnalyzer.band(bin*44100d/SpectrumAnalyzer.N);
        assertEquals(expected,peak(db));assertEquals(-6.02,db[expected],.05);
    }
    @Test public void oppositeStereoPhaseDoesNotCancel(){
        SpectrumAnalyzer spectrum=new SpectrumAnalyzer();float[] same=new float[SpectrumAnalyzer.BANDS],opposite=same.clone(),single=same.clone();
        spectrum.analyze(tone(150,.5,1),same);spectrum.analyze(tone(150,.5,-1),opposite);spectrum.analyze(tone(150,.5,0),single);
        int k=peak(same);assertEquals(same[k],opposite[k],.05);assertEquals(same[k]-3.0103,single[k],.05);
    }
    @Test public void silenceAndReuseClearPreviousSpectrum(){
        SpectrumAnalyzer a=new SpectrumAnalyzer();float[] db=new float[SpectrumAnalyzer.BANDS];a.analyze(tone(25,.8,1),db);a.analyze(new short[SpectrumMonitor.SAMPLES],db);
        for(float x:db)assertEquals(SpectrumAnalyzer.FLOOR,x,0);
    }
    @Test public void ringReturnsNewestCompleteWindow(){
        SpectrumMonitor m=new SpectrumMonitor();Object owner=new Object();m.enable(owner,"job");short[] block=new short[2048],dest=new short[SpectrumMonitor.SAMPLES];
        for(int i=0;i<6;i++){Arrays.fill(block,(short)(i+1));m.offer("job",10,block,0,block.length);}
        long seq=m.copy(owner,"job",10,-1,dest);assertTrue(seq>=0);
        for(int i=0;i<dest.length;i++)assertEquals(3+i/2048,dest[i]);
        assertEquals(-1,m.copy(owner,"job",10,seq,dest));
    }
    @Test public void inactiveWrongOwnerAndRevisionNeverExposeStaleData(){
        SpectrumMonitor m=new SpectrumMonitor();Object a=new Object(),b=new Object();short[] full=new short[SpectrumMonitor.SAMPLES],dest=full.clone();
        m.offer("job",2,full,0,full.length);m.enable(a,"job");assertEquals(-1,m.copy(a,"job",2,-1,dest));
        m.offer("other",2,full,0,full.length);assertEquals(-1,m.copy(a,"job",2,-1,dest));
        m.offer("job",2,full,0,full.length);assertTrue(m.copy(a,"job",2,-1,dest)>=0);m.restart("job",3);assertEquals(-1,m.copy(a,"job",2,-1,dest));assertEquals(-1,m.copy(a,"job",3,-1,dest));
        m.enable(b,"new");m.disable(a);m.offer("new",4,full,0,full.length);assertTrue(m.copy(b,"new",4,-1,dest)>=0);m.disable(b);assertEquals(-1,m.copy(b,"new",4,-1,dest));
    }
    @Test public void partialWritesAndSeekResetRing(){
        SpectrumMonitor m=new SpectrumMonitor();Object owner=new Object();m.enable(owner,"job");short[] full=new short[SpectrumMonitor.SAMPLES],dest=full.clone();
        for(int i=0;i<full.length;i++)full[i]=(short)i;
        m.offer("job",1,full,0,3000);assertEquals(-1,m.copy(owner,"job",1,-1,dest));m.offer("job",1,full,3000,full.length-3000);
        assertTrue(m.copy(owner,"job",1,-1,dest)>=0);assertArrayEquals(full,dest);
        m.offer("job",2,full,0,4000);assertEquals(-1,m.copy(owner,"job",1,-1,dest));assertEquals(-1,m.copy(owner,"job",2,-1,dest));
    }
    @Test public void playbackSnapshotReusesImmutableDspAndInvalidatesOnChanges()throws Exception{
        File dir=temp.newFolder();MixerState s=new MixerState();s.select(new JobStore.Result("test","song",new String[]{"V","I"},new File[]{new File(dir,"a"),new File(dir,"b")},44100));
        MixDsp.Spec a=s.playbackSnapshot().spec();s.seek(100);assertSame(a,s.playbackSnapshot().spec());s.volume(0,.4f);MixDsp.Spec b=s.playbackSnapshot().spec();assertNotSame(a,b);assertEquals(.4f,b.gains[0],0);assertEquals(1,a.gains[0],0);
        s.toggleMute(0);assertEquals(0,s.playbackSnapshot().spec().gains[0],0);s.toggleMute(0);s.toggleSolo(0);assertEquals(0,s.playbackSnapshot().spec().gains[1],0);
        s.eq(0,1,6);assertEquals(6,s.playbackSnapshot().spec().eq[1],0);s.param(0,0,-8);assertEquals(-8,s.playbackSnapshot().spec().param[0],0);s.master(2,true);assertTrue(s.playbackSnapshot().spec().limiter);s.fades(100,300);assertEquals(100,s.playbackSnapshot().spec().fadeIn);
        s.reset();assertTrue(s.playbackSnapshot().spec().neutral());s.clear();assertEquals(0,s.playbackSnapshot().spec().gains.length);
    }
}
