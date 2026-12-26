package io.leostrange.uvr;

import java.io.*;
import java.nio.file.*;
import java.util.Arrays;

/** Per-result mixer controls; malformed presets are ignored, never invalidate audio. */
final class MixerPreset {
    private static final int MAGIC=0x53544d31;
    static final String NAME="mixer.meta";
    final float[] volumes;final boolean[] mute,solo;final long position;
    MixerPreset(float[] v,boolean[] m,boolean[] s,long p){volumes=v.clone();mute=m.clone();solo=s.clone();position=p;}
    static MixerPreset defaults(int n){float[] v=new float[n];Arrays.fill(v,1);return new MixerPreset(v,new boolean[n],new boolean[n],0);}
    static MixerPreset read(File dir,int count,long frames){
        MixerPreset defaults=defaults(count);File file=new File(dir,NAME);
        if(!file.isFile()||file.length()!=16L+6L*count)return defaults;
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
            if(in.readInt()!=MAGIC||in.readInt()!=count)return defaults;
            long p=in.readLong();float[] v=new float[count];boolean[] m=new boolean[count],s=new boolean[count];
            for(int i=0;i<count;i++){v[i]=in.readFloat();if(!Float.isFinite(v[i])||v[i]<0||v[i]>1)return defaults;m[i]=in.readBoolean();s[i]=in.readBoolean();}
            return new MixerPreset(v,m,s,Math.max(0,Math.min(frames,p)));
        }catch(IOException e){return defaults;}
    }
    static void write(File dir,MixerPreset p)throws IOException{
        int count=p.volumes.length;if((count!=2&&count!=4)||p.mute.length!=count||p.solo.length!=count||!dir.isDirectory())throw new IOException("Invalid mixer preset");
        File temp=new File(dir,NAME+".tmp"),target=new File(dir,NAME);
        try{
            try(FileOutputStream file=new FileOutputStream(temp);DataOutputStream out=new DataOutputStream(file)){
                out.writeInt(MAGIC);out.writeInt(count);out.writeLong(p.position);
                for(int i=0;i<count;i++){float v=p.volumes[i];if(!Float.isFinite(v)||v<0||v>1)throw new IOException("Invalid gain");out.writeFloat(v);out.writeBoolean(p.mute[i]);out.writeBoolean(p.solo[i]);}
                out.flush();file.getFD().sync();
            }
            Files.move(temp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{temp.delete();}
    }
}
