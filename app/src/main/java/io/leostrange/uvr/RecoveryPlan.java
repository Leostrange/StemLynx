package io.leostrange.uvr;

import java.io.*;
import java.util.Base64;

/** Frozen arguments for a user-initiated retry. No audio samples or model copies. */
final class RecoveryPlan {
    private static final int LEGACY=0x53524a31,V2=0x53524a32,MAGIC=0x53524a33;
    final String source,data,model;final int mode,quality,threads,cleanup,format,treeGrant,resource,backendMode;final boolean reference,xnnpack,history;
    final String[] inputs,names;final int[] acquired;
    RecoveryPlan(String source,String data,String model,int mode,int quality,int threads,int cleanup,boolean reference,boolean xnnpack,
                 String[] inputs,String[] names,int[] acquired,int treeGrant,int format,boolean history){
        this(source,data,model,mode,quality,threads,cleanup,reference,xnnpack,inputs,names,acquired,treeGrant,format,history,0);
    }
    RecoveryPlan(String source,String data,String model,int mode,int quality,int threads,int cleanup,boolean reference,boolean xnnpack,
                 String[] inputs,String[] names,int[] acquired,int treeGrant,int format,boolean history,int resource){
        this(source,data,model,mode,quality,threads,cleanup,reference,xnnpack,inputs,names,acquired,treeGrant,format,history,resource,xnnpack?1:0);
    }
    RecoveryPlan(String source,String data,String model,int mode,int quality,int threads,int cleanup,boolean reference,boolean xnnpack,
                 String[] inputs,String[] names,int[] acquired,int treeGrant,int format,boolean history,int resource,int backendMode){
        if(backendMode<0||backendMode>2)throw new IllegalArgumentException("Invalid backend");
        this.backendMode=backendMode;
        if(resource<0||resource>1)throw new IllegalArgumentException("Invalid resource profile");this.resource=resource;
        if(!text(source,4096)||!uri(data)||model==null||model.length()>128||mode<0||mode>3||quality<0||quality>2||threads<0||threads>8||cleanup<0||cleanup>3||format<0||format>2||(treeGrant&~3)!=0)throw new IllegalArgumentException("Invalid recovery request");
        if(inputs==null){if(names!=null||acquired!=null||treeGrant!=0)throw new IllegalArgumentException("Invalid single request");}
        else {
            if(inputs.length<2||inputs.length>BatchPlan.MAX_FILES||names==null||acquired==null||names.length!=inputs.length||acquired.length!=inputs.length)throw new IllegalArgumentException("Invalid queue");
            for(int i=0;i<inputs.length;i++)if(!uri(inputs[i])||!text(names[i],4096)||(acquired[i]&~1)!=0)throw new IllegalArgumentException("Invalid queue item");
        }
        this.source=source;this.data=data;this.model=model;this.mode=mode;this.quality=quality;this.threads=threads;this.cleanup=cleanup;this.reference=reference;this.xnnpack=backendMode==1;
        this.inputs=inputs==null?null:inputs.clone();this.names=names==null?null:names.clone();this.acquired=acquired==null?null:acquired.clone();this.treeGrant=treeGrant;this.format=format;this.history=history;
    }
    private static boolean text(String s,int max){return s!=null&&!s.isEmpty()&&s.length()<=max;}
    private static boolean uri(String s){return text(s,8192)&&s.startsWith("content://");}
    boolean usesModel(String id,String[] kit){
        if(id==null)return false;
        if(mode==0)return id.equals(model);
        if(mode==1)for(String required:kit)if(id.equals(required))return true;
        return false;
    }
    boolean batch(){return inputs!=null;}
    int total(){return batch()?inputs.length:1;}
    String encode(){
        try{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(DataOutputStream out=new DataOutputStream(bytes)){
                out.writeInt(MAGIC);out.writeUTF(source);out.writeUTF(data);out.writeUTF(model);out.writeInt(mode);out.writeInt(quality);out.writeInt(threads);out.writeInt(cleanup);out.writeBoolean(reference);out.writeBoolean(xnnpack);out.writeInt(resource);out.writeInt(backendMode);
                out.writeInt(batch()?inputs.length:0);if(batch()){out.writeInt(treeGrant);out.writeInt(format);out.writeBoolean(history);for(int i=0;i<inputs.length;i++){out.writeUTF(inputs[i]);out.writeUTF(names[i]);out.writeInt(acquired[i]);}}
            }
            return Base64.getEncoder().encodeToString(bytes.toByteArray());
        }catch(IOException impossible){throw new IllegalStateException(impossible);}
    }
    static RecoveryPlan decode(String encoded){
        if(encoded==null||encoded.isEmpty()||encoded.length()>2_000_000)return null;
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(encoded)))){
            int magic=in.readInt();if(magic!=MAGIC&&magic!=V2&&magic!=LEGACY)return null;String source=in.readUTF(),data=in.readUTF(),model=in.readUTF();int mode=in.readInt(),quality=in.readInt(),threads=in.readInt(),cleanup=in.readInt();boolean reference=in.readBoolean(),xnnpack=in.readBoolean();int resource=magic!=LEGACY?in.readInt():0;int backendMode=magic==MAGIC?in.readInt():xnnpack?1:0;
            int n=in.readInt();if(n<0||n>BatchPlan.MAX_FILES||n==1)return null;
            String[] inputs=null,names=null;int[] acquired=null;int treeGrant=0,format=0;boolean history=false;
            if(n>0){inputs=new String[n];names=new String[n];acquired=new int[n];treeGrant=in.readInt();format=in.readInt();history=in.readBoolean();for(int i=0;i<n;i++){inputs[i]=in.readUTF();names[i]=in.readUTF();acquired[i]=in.readInt();}}
            RecoveryPlan plan=new RecoveryPlan(source,data,model,mode,quality,threads,cleanup,reference,xnnpack,inputs,names,acquired,treeGrant,format,history,resource,backendMode);
            return in.read()==-1?plan:null;
        }catch(IOException|IllegalArgumentException ex){return null;}
    }
    static int checkpoint(int previous,int next,int total){
        if(previous<0||previous>total||next!=previous+1||next>total)throw new IllegalArgumentException("Invalid checkpoint");
        return next;
    }
}
