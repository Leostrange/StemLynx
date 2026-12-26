package io.leostrange.uvr;

import java.io.*;
import java.util.*;

/** Small locally stored effects-only library. No track gain, mute, solo or timeline data. */
final class EffectPresetLibrary {
    static final int LIMIT=24;
    private static final int MAGIC=0x53504631;
    static final class Entry {
        final String name;final String[] stems;final MixDsp.Spec spec;
        Entry(String name,String[] stems,MixDsp.Spec spec){
            name=name==null?"":name.trim();
            if(name.isEmpty()||name.length()>48||stems==null||(stems.length!=2&&stems.length!=4)||spec==null||spec.pan.length!=stems.length)throw new IllegalArgumentException("Invalid preset");
            for(String stem:stems)if(stem==null||stem.isEmpty()||stem.length()>64)throw new IllegalArgumentException("Invalid stem");
            this.name=name;this.stems=stems.clone();float[] neutral=new float[stems.length];Arrays.fill(neutral,1);
            this.spec=new MixDsp.Spec(neutral,spec.pan,spec.eq,spec.fadeIn,spec.fadeOut,spec.compressor,spec.limiter,spec.param);
        }
        boolean matches(String[] layout){return Arrays.equals(stems,layout);}
    }
    private final List<Entry> entries=new ArrayList<>();
    List<Entry> matching(String[] layout){List<Entry> found=new ArrayList<>();for(Entry e:entries)if(e.matches(layout))found.add(e);return found;}
    void add(Entry entry){
        if(entries.size()>=LIMIT)throw new IllegalArgumentException("Preset limit");
        for(Entry e:entries)if(e.matches(entry.stems)&&e.name.equalsIgnoreCase(entry.name))throw new IllegalArgumentException("Duplicate preset");
        entries.add(entry);
    }
    void remove(Entry entry){entries.remove(entry);}
    String encode(){
        try{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(DataOutputStream out=new DataOutputStream(bytes)){
                out.writeInt(MAGIC);out.writeInt(entries.size());
                for(Entry e:entries){out.writeUTF(e.name);out.writeInt(e.stems.length);for(String stem:e.stems)out.writeUTF(stem);
                    MixDsp.Spec s=e.spec;for(float x:s.pan)out.writeFloat(x);for(float x:s.eq)out.writeFloat(x);for(float x:s.param)out.writeFloat(x);
                    out.writeLong(s.fadeIn);out.writeLong(s.fadeOut);out.writeInt(s.compressor);out.writeBoolean(s.limiter);
                }
            }
            return Base64.getEncoder().encodeToString(bytes.toByteArray());
        }catch(IOException impossible){throw new IllegalStateException(impossible);}
    }
    static EffectPresetLibrary decode(String encoded){
        EffectPresetLibrary library=new EffectPresetLibrary();
        if(encoded==null||encoded.isEmpty()||encoded.length()>65536)return library;
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(encoded)))){
            if(in.readInt()!=MAGIC)return new EffectPresetLibrary();int count=in.readInt();if(count<0||count>LIMIT)return new EffectPresetLibrary();
            for(int i=0;i<count;i++){
                String name=in.readUTF();int n=in.readInt();if(n!=2&&n!=4)throw new IOException("Invalid track count");String[] stems=new String[n];for(int j=0;j<n;j++)stems[j]=in.readUTF();
                float[] g=new float[n],p=new float[n],eq=new float[n*3],param=new float[n*ParametricEq.STRIDE];Arrays.fill(g,1);
                for(int j=0;j<p.length;j++)p[j]=in.readFloat();for(int j=0;j<eq.length;j++)eq[j]=in.readFloat();for(int j=0;j<param.length;j++)param[j]=in.readFloat();
                library.add(new Entry(name,stems,new MixDsp.Spec(g,p,eq,in.readLong(),in.readLong(),in.readInt(),in.readBoolean(),param)));
            }
            return in.read()==-1?library:new EffectPresetLibrary();
        }catch(IOException|IllegalArgumentException ex){return new EffectPresetLibrary();}
    }
}
