package io.leostrange.uvr;

import java.io.*;
import java.nio.file.*;
import java.util.Arrays;

/** Per-result mixer controls; malformed presets are ignored, never invalidate audio. */
final class MixerPreset {
    private static final int LEGACY=0x53544d31,V2=0x53544d32,V3=0x53544d33,MAGIC=0x53544d34;
    static final String NAME="mixer.meta";
    final float[] volumes,pan,eq,param;final boolean[] mute,solo;final long position,fadeIn,fadeOut,loopStart,loopEnd;final boolean loop,limiter;final int compressor;
    MixerPreset(float[] v,boolean[] m,boolean[] s,long p){this(v,m,s,p,new float[v.length],new float[v.length*3],0,0,0,0,false);}
    MixerPreset(float[] v,boolean[] m,boolean[] s,long p,float[] pan,float[] eq,long fadeIn,long fadeOut,long loopStart,long loopEnd,boolean loop){
        this(v,m,s,p,pan,eq,fadeIn,fadeOut,loopStart,loopEnd,loop,0,false);
    }
    MixerPreset(float[] v,boolean[] m,boolean[] s,long p,float[] pan,float[] eq,long fadeIn,long fadeOut,long loopStart,long loopEnd,boolean loop,int compressor,boolean limiter){
        this(v,m,s,p,pan,eq,fadeIn,fadeOut,loopStart,loopEnd,loop,compressor,limiter,ParametricEq.defaults(v.length));
    }
    MixerPreset(float[] v,boolean[] m,boolean[] s,long p,float[] pan,float[] eq,long fadeIn,long fadeOut,long loopStart,long loopEnd,boolean loop,int compressor,boolean limiter,float[] param){
        ParametricEq.validate(param,v.length);this.param=param.clone();MasterDynamics.validate(compressor);this.compressor=compressor;this.limiter=limiter;volumes=v.clone();mute=m.clone();solo=s.clone();position=p;this.pan=pan.clone();this.eq=eq.clone();this.fadeIn=fadeIn;this.fadeOut=fadeOut;this.loopStart=loopStart;this.loopEnd=loopEnd;this.loop=loop;
    }
    static MixerPreset defaults(int n){float[] v=new float[n];Arrays.fill(v,1);return new MixerPreset(v,new boolean[n],new boolean[n],0);}
    static MixerPreset read(File dir,int count,long frames){
        MixerPreset defaults=defaults(count);File file=new File(dir,NAME);
        if(!file.isFile()||(file.length()!=16L+6L*count&&file.length()!=49L+22L*count&&file.length()!=54L+22L*count&&file.length()!=54L+46L*count))return defaults;
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
            int magic=in.readInt();if((magic!=MAGIC&&magic!=V3&&magic!=V2&&magic!=LEGACY)||in.readInt()!=count)return defaults;
            long p=in.readLong();float[] v=new float[count];boolean[] m=new boolean[count],s=new boolean[count];
            for(int i=0;i<count;i++){v[i]=in.readFloat();if(!Float.isFinite(v[i])||v[i]<0||v[i]>1)return defaults;m[i]=in.readBoolean();s[i]=in.readBoolean();}
            p=Math.max(0,Math.min(frames,p));
            if(magic==LEGACY)return in.read()==-1?new MixerPreset(v,m,s,p):defaults;
            float[] pan=new float[count],eq=new float[count*3];for(int i=0;i<count;i++)pan[i]=in.readFloat();for(int i=0;i<eq.length;i++)eq[i]=in.readFloat();
            long fi=in.readLong(),fo=in.readLong(),a=in.readLong(),b=in.readLong();boolean loop=in.readBoolean();
            int compressor=magic==MAGIC||magic==V3?in.readInt():0;boolean limiter=(magic==MAGIC||magic==V3)&&in.readBoolean();
            float[] param=ParametricEq.defaults(count);if(magic==MAGIC)for(int i=0;i<param.length;i++)param[i]=in.readFloat();
            new MixDsp.Spec(v,pan,eq,fi,fo,compressor,limiter,param);
            if(in.read()!=-1)return defaults;
            a=Math.max(0,Math.min(frames,a));b=Math.max(a,Math.min(frames,b));if(b-a<LoopRange.MIN){a=0;b=frames;loop=false;}
            return new MixerPreset(v,m,s,p,pan,eq,fi,fo,a,b,loop,compressor,limiter,param);
        }catch(IOException|IllegalArgumentException e){return defaults;}
    }
    static void write(File dir,MixerPreset p)throws IOException{
        int count=p.volumes.length;if((count!=2&&count!=4)||p.mute.length!=count||p.solo.length!=count||!dir.isDirectory())throw new IOException("Invalid mixer preset");
        try{new MixDsp.Spec(p.volumes,p.pan,p.eq,p.fadeIn,p.fadeOut,p.compressor,p.limiter,p.param);}catch(IllegalArgumentException e){throw new IOException("Invalid effects",e);}
        File temp=new File(dir,NAME+".tmp"),target=new File(dir,NAME);
        try{
            try(FileOutputStream file=new FileOutputStream(temp);DataOutputStream out=new DataOutputStream(file)){
                out.writeInt(MAGIC);out.writeInt(count);out.writeLong(p.position);
                for(int i=0;i<count;i++){float v=p.volumes[i];if(!Float.isFinite(v)||v<0||v>1)throw new IOException("Invalid gain");out.writeFloat(v);out.writeBoolean(p.mute[i]);out.writeBoolean(p.solo[i]);}
                for(float x:p.pan)out.writeFloat(x);for(float x:p.eq)out.writeFloat(x);out.writeLong(p.fadeIn);out.writeLong(p.fadeOut);out.writeLong(p.loopStart);out.writeLong(p.loopEnd);out.writeBoolean(p.loop);out.writeInt(p.compressor);out.writeBoolean(p.limiter);for(float x:p.param)out.writeFloat(x);
                out.flush();file.getFD().sync();
            }
            Files.move(temp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{temp.delete();}
    }
}
