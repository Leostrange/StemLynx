package io.leostrange.uvr;

import java.io.File;

/** One process-wide mixer; controls remain independent of activity lifecycle. */
final class MixerState {
    static final MixerState INSTANCE=new MixerState();
    private String id;private long frames,position,revision;
    private float[] volumes=new float[0];private boolean[] mute=new boolean[0],solo=new boolean[0];
    private boolean playing,original,referenceAvailable;private File directory;private String error="";
    synchronized void select(JobStore.Result r){
        if(r.id.equals(id))return;persist();id=r.id;frames=r.frames;revision++;playing=false;error="";
        directory=r.files[0].getParentFile();MixerPreset p=MixerPreset.read(directory,r.files.length,frames);
        position=p.position;volumes=p.volumes;mute=p.mute;solo=p.solo;original=false;referenceAvailable=ReferenceWave.available(directory,frames)!=null;
    }
    synchronized void clear(){id=null;directory=null;frames=position=0;revision++;playing=false;original=false;referenceAvailable=false;error="";volumes=new float[0];mute=new boolean[0];solo=new boolean[0];}
    synchronized void persist(){if(directory==null||!directory.isDirectory())return;try{MixerPreset.write(directory,new MixerPreset(volumes,mute,solo,position));}catch(java.io.IOException ignored){}}
    synchronized void persistFor(String job){if(job!=null&&job.equals(id))persist();}
    synchronized void compare(boolean enabled){if(enabled&&!referenceAvailable)return;if(original!=enabled){original=enabled;revision++;}}
    synchronized void disableReference(String job){if(job.equals(id)){referenceAvailable=false;compare(false);}}
    synchronized Snapshot snapshot(){return new Snapshot(id,frames,position,revision,playing,error,volumes.clone(),mute.clone(),solo.clone(),original,referenceAvailable);}
    synchronized void play(){if(position>=frames){position=0;revision++;}playing=true;error="";}
    synchronized void pause(){playing=false;}
    synchronized void seek(long frame){position=Math.max(0,Math.min(frames,frame));revision++;}
    synchronized void position(String job,long epoch,long p){if(job.equals(id)&&epoch==revision)position=Math.max(0,Math.min(frames,p));}
    synchronized void ended(String job,long epoch){if(job.equals(id)&&epoch==revision){position=frames;playing=false;}}
    synchronized void fail(String job,String message){if(job.equals(id)){playing=false;error=message;}}
    synchronized void volume(int i,float v){if(i>=0&&i<volumes.length)volumes[i]=Math.max(0,Math.min(1,v));}
    synchronized void toggleMute(int i){if(i>=0&&i<mute.length)mute[i]=!mute[i];}
    synchronized void toggleSolo(int i){if(i>=0&&i<solo.length)solo[i]=!solo[i];}
    synchronized void reset(){java.util.Arrays.fill(volumes,1);java.util.Arrays.fill(mute,false);java.util.Arrays.fill(solo,false);}
    static final class Snapshot {
        final String id,error;final long frames,position,revision;final boolean playing,original,referenceAvailable;final float[] volumes;final boolean[] mute,solo;
        Snapshot(String id,long frames,long pos,long rev,boolean playing,String error,float[] v,boolean[] m,boolean[] s,boolean original,boolean referenceAvailable){this.id=id;this.frames=frames;position=pos;revision=rev;this.playing=playing;this.error=error;volumes=v;mute=m;solo=s;this.original=original;this.referenceAvailable=referenceAvailable;}
        long ms(){return position*1000/44100;}
    }
}
