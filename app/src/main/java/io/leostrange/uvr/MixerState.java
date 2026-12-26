package io.leostrange.uvr;

import java.io.File;

/** One process-wide mixer; controls remain independent of activity lifecycle. */
final class MixerState {
    static final MixerState INSTANCE=new MixerState();
    private final PeakMeter meter=new PeakMeter();private MixDsp.Spec cachedSpec;private String id;private long frames,position,revision;
    private float[] volumes=new float[0],pan=new float[0],eq=new float[0],param=new float[0];private long fadeIn,fadeOut,loopStart,loopEnd;private boolean loop,limiter;private int compressor;private boolean[] mute=new boolean[0],solo=new boolean[0];
    private boolean playing,original,referenceAvailable;private File directory;private String error="";
    synchronized void select(JobStore.Result r){
        if(r.id.equals(id))return;cachedSpec=null;persist();meter.clear();id=r.id;frames=r.frames;revision++;playing=false;error="";
        directory=r.files[0].getParentFile();MixerPreset p=MixerPreset.read(directory,r.files.length,frames);
        compressor=p.compressor;limiter=p.limiter;position=p.position;volumes=p.volumes;mute=p.mute;solo=p.solo;pan=p.pan;eq=p.eq;param=p.param;fadeIn=p.fadeIn;fadeOut=p.fadeOut;loopStart=p.loopStart;loopEnd=p.loopEnd>p.loopStart?p.loopEnd:frames;loop=p.loop&&LoopRange.valid(loopStart,loopEnd,frames);original=false;referenceAvailable=ReferenceWave.available(directory,frames)!=null;
    }
    synchronized void clear(){cachedSpec=null;compressor=0;limiter=false;meter.clear();id=null;directory=null;frames=position=0;revision++;playing=false;original=false;referenceAvailable=false;error="";volumes=new float[0];pan=new float[0];eq=new float[0];param=new float[0];fadeIn=fadeOut=loopStart=loopEnd=0;loop=false;mute=new boolean[0];solo=new boolean[0];}
    synchronized void persist(){if(directory==null||!directory.isDirectory())return;try{MixerPreset.write(directory,new MixerPreset(volumes,mute,solo,position,pan,eq,fadeIn,fadeOut,loopStart,loopEnd,loop,compressor,limiter,param));}catch(java.io.IOException ignored){}}
    synchronized void persistFor(String job){if(job!=null&&job.equals(id))persist();}
    synchronized void compare(boolean enabled){if(enabled&&!referenceAvailable)return;if(original!=enabled){original=enabled;meter.clear();revision++;}}
    synchronized void disableReference(String job){if(job.equals(id)){referenceAvailable=false;compare(false);}}
    synchronized Snapshot snapshot(){return new Snapshot(id,frames,position,revision,playing,error,volumes.clone(),mute.clone(),solo.clone(),original,referenceAvailable,pan.clone(),eq.clone(),fadeIn,fadeOut,loopStart,loopEnd,loop,meter.level(System.nanoTime()),meter.clipped(),compressor,limiter,param.clone());}
    synchronized void meter(String job,long epoch,double peak,int clipped){if(job.equals(id)&&epoch==revision&&playing)meter.update(peak,clipped,System.nanoTime());}
    synchronized void clearMeter(){meter.clear();}
    synchronized void play(){if(loop&&(position<loopStart||position>=loopEnd)){position=loopStart;revision++;}else if(position>=frames){position=0;revision++;}playing=true;error="";}
    synchronized void pause(){playing=false;}
    synchronized void seek(long frame){position=Math.max(0,Math.min(frames,frame));if(loop&&(position<loopStart||position>=loopEnd))loop=false;revision++;}
    synchronized void position(String job,long epoch,long p){if(job.equals(id)&&epoch==revision)position=Math.max(0,Math.min(frames,p));}
    synchronized void ended(String job,long epoch){if(job.equals(id)&&epoch==revision){position=frames;playing=false;}}
    synchronized void fail(String job,String message){if(job.equals(id)){playing=false;error=message;}}
    synchronized void volume(int i,float v){cachedSpec=null;if(i>=0&&i<volumes.length)volumes[i]=Math.max(0,Math.min(1,v));}
    synchronized void toggleMute(int i){cachedSpec=null;if(i>=0&&i<mute.length)mute[i]=!mute[i];}
    synchronized void toggleSolo(int i){cachedSpec=null;if(i>=0&&i<solo.length)solo[i]=!solo[i];}
    synchronized void pan(int i,float v){cachedSpec=null;if(i>=0&&i<pan.length&&Float.isFinite(v))pan[i]=Math.max(-1,Math.min(1,v));}
    synchronized void eq(int i,int band,float v){cachedSpec=null;if(i>=0&&i<pan.length&&band>=0&&band<3&&Float.isFinite(v))eq[i*3+band]=Math.max(-12,Math.min(12,v));}
    synchronized void fades(long in,long out){cachedSpec=null;fadeIn=Math.max(0,Math.min(MixDsp.MAX_FADE,in));fadeOut=Math.max(0,Math.min(MixDsp.MAX_FADE,out));}
    synchronized boolean markLoop(boolean start){long a=start?position:loopStart,b=start?loopEnd:position;if(!LoopRange.valid(a,b,frames))return false;loopStart=a;loopEnd=b;if(loop&&(position<loopStart||position>=loopEnd))position=loopStart;revision++;return true;}
    synchronized boolean toggleLoop(){if(loop){loop=false;revision++;return true;}if(!LoopRange.valid(loopStart,loopEnd,frames))return false;loop=true;if(position<loopStart||position>=loopEnd)position=loopStart;revision++;return true;}
    synchronized void loopBack(String job,long epoch){if(job.equals(id)&&epoch==revision&&loop){position=loopStart;revision++;}}
    synchronized void param(int track,int index,float value){cachedSpec=null;
        if(track<0||track>=pan.length||index<0||index>=ParametricEq.STRIDE||!Float.isFinite(value))return;
        int kind=index%3;float v=kind==0?Math.max(-12,Math.min(12,value)):Math.max(0,Math.min(kind==1?ParametricEq.FREQUENCIES.length-1:ParametricEq.Q.length-1,Math.round(value)));
        param[track*ParametricEq.STRIDE+index]=v;
    }
    synchronized void applyEffects(MixDsp.Spec spec){cachedSpec=null;
        if(spec.pan.length!=pan.length)throw new IllegalArgumentException("Different stem count");
        pan=spec.pan.clone();eq=spec.eq.clone();param=spec.param.clone();fadeIn=spec.fadeIn;fadeOut=spec.fadeOut;compressor=spec.compressor;limiter=spec.limiter;
    }
    synchronized void master(int mode,boolean limit){cachedSpec=null;MasterDynamics.validate(mode);compressor=mode;limiter=limit;}
    synchronized void reset(){cachedSpec=null;param=ParametricEq.defaults(pan.length);compressor=0;limiter=false;java.util.Arrays.fill(pan,0);java.util.Arrays.fill(eq,0);fadeIn=fadeOut=0;java.util.Arrays.fill(volumes,1);java.util.Arrays.fill(mute,false);java.util.Arrays.fill(solo,false);}
    synchronized PlaybackSnapshot playbackSnapshot(){
        if(cachedSpec==null)cachedSpec=new MixDsp.Spec(PcmMixer.gains(volumes,mute,solo),pan,eq,fadeIn,fadeOut,compressor,limiter,param);
        return new PlaybackSnapshot(id,position,revision,loopEnd,playing,original,loop,cachedSpec);
    }
    static final class PlaybackSnapshot {
        final String id;final long position,revision,loopEnd;final boolean playing,original,loop;private final MixDsp.Spec spec;
        PlaybackSnapshot(String id,long position,long revision,long loopEnd,boolean playing,boolean original,boolean loop,MixDsp.Spec spec){this.id=id;this.position=position;this.revision=revision;this.loopEnd=loopEnd;this.playing=playing;this.original=original;this.loop=loop;this.spec=spec;}
        MixDsp.Spec spec(){return spec;}
    }
    static final class Snapshot {
        final String id,error;final long frames,position,revision;final boolean playing,original,referenceAvailable,loop;final int compressor;final boolean limiter;final double peak;final long clipped;final float[] volumes,pan,eq,param;final long fadeIn,fadeOut,loopStart,loopEnd;final boolean[] mute,solo;
        Snapshot(String id,long frames,long pos,long rev,boolean playing,String error,float[] v,boolean[] m,boolean[] s,boolean original,boolean referenceAvailable,float[] pan,float[] eq,long fadeIn,long fadeOut,long loopStart,long loopEnd,boolean loop,double peak,long clipped,int compressor,boolean limiter,float[] param){this.param=param;this.compressor=compressor;this.limiter=limiter;this.id=id;this.frames=frames;position=pos;revision=rev;this.playing=playing;this.error=error;volumes=v;mute=m;solo=s;this.original=original;this.referenceAvailable=referenceAvailable;this.pan=pan;this.eq=eq;this.fadeIn=fadeIn;this.fadeOut=fadeOut;this.loopStart=loopStart;this.loopEnd=loopEnd;this.loop=loop;this.peak=peak;this.clipped=clipped;}
        MixDsp.Spec spec(){return new MixDsp.Spec(PcmMixer.gains(volumes,mute,solo),pan,eq,fadeIn,fadeOut,compressor,limiter,param);}
        long ms(){return position*1000/44100;}
    }
}
