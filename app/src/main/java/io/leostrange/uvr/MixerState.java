package io.leostrange.uvr;

/** One process-wide mixer; controls remain independent of activity lifecycle. */
final class MixerState {
    static final MixerState INSTANCE=new MixerState();
    private String id;private long frames,position,revision;
    private float[] volumes=new float[0];private boolean[] mute=new boolean[0],solo=new boolean[0];
    private boolean playing;private String error="";
    synchronized void select(JobStore.Result r){if(r.id.equals(id))return;id=r.id;frames=r.frames;position=0;revision++;playing=false;error="";volumes=new float[r.files.length];java.util.Arrays.fill(volumes,1);mute=new boolean[volumes.length];solo=new boolean[volumes.length];}
    synchronized void clear(){id=null;frames=position=0;revision++;playing=false;error="";volumes=new float[0];mute=new boolean[0];solo=new boolean[0];}
    synchronized Snapshot snapshot(){return new Snapshot(id,frames,position,revision,playing,error,volumes.clone(),mute.clone(),solo.clone());}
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
        final String id,error;final long frames,position,revision;final boolean playing;final float[] volumes;final boolean[] mute,solo;
        Snapshot(String id,long frames,long pos,long rev,boolean playing,String error,float[] v,boolean[] m,boolean[] s){this.id=id;this.frames=frames;position=pos;revision=rev;this.playing=playing;this.error=error;volumes=v;mute=m;solo=s;}
        long ms(){return position*1000/44100;}
    }
}
