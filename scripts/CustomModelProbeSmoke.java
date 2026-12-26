package io.leostrange.uvr;

import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Standalone desktop ORT test. Builds tiny public-domain identity/division
 * ONNX graphs directly as protobuf, with no external model or audio assets. */
public final class CustomModelProbeSmoke {
    private static byte[] concat(byte[]... parts)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();for(byte[] p:parts)b.write(p);return b.toByteArray();}
    private static byte[] var(long value)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();while((value&~127L)!=0){b.write((int)(value&127)|128);value>>>=7;}b.write((int)value);return b.toByteArray();}
    private static byte[] integer(int field,long n)throws IOException{return concat(var(field*8),var(n));}
    private static byte[] msg(int field,byte[] content)throws IOException{return concat(var(field*8+2),var(content.length),content);}
    private static byte[] txt(int field,String s)throws IOException{return msg(field,s.getBytes("UTF-8"));}
    private static byte[] value(String name,long[] shape)throws IOException{
        ByteArrayOutputStream dims=new ByteArrayOutputStream();for(long n:shape)dims.write(msg(1,n==-1?txt(2,"batch"):integer(1,n)));
        return concat(txt(1,name),msg(2,msg(1,concat(integer(1,1),msg(2,dims.toByteArray())))));
    }
    private static File fixture(File dir,String name,String op,long[] shape)throws IOException{
        byte[] node=concat(txt(1,"input"),"Div".equals(op)?txt(1,"input"):new byte[0],txt(2,"output"),txt(4,op));
        byte[] graph=concat(msg(1,node),txt(2,name),msg(11,value("input",shape)),msg(12,value("output",shape)));
        byte[] model=concat(integer(1,8),msg(7,graph),msg(8,integer(2,13)));
        File f=new File(dir,name+".onnx");try(FileOutputStream out=new FileOutputStream(f)){out.write(model);}return f;
    }
    private static void mustReject(File f)throws Exception{
        try{CustomModelProbe.check(f,new AtomicBoolean());throw new AssertionError("Accepted "+f.getName());}
        catch(IOException expected){System.out.println("REJECT "+f.getName()+": "+expected.getMessage());}
    }
    public static void main(String[] args)throws Exception{
        File dir=new File(args[0]);dir.mkdirs();
        File valid=fixture(dir,"identity","Identity",new long[]{-1,4,1025,32});
        CustomMdx.Shape shape=CustomModelProbe.check(valid,new AtomicBoolean());
        if(shape.freq!=1025||shape.frames!=32)throw new AssertionError("shape");
        mustReject(fixture(dir,"wrongchannels","Identity",new long[]{1,2,1025,32}));
        mustReject(fixture(dir,"nonfinite","Div",new long[]{1,4,1025,32}));
        try{CustomModelProbe.check(valid,new AtomicBoolean(true));throw new AssertionError("cancellation");}catch(InterruptedIOException expected){}
        ModelConfig cfg=CustomMdx.config(shape,2048,1,"Vocals");
        int n=8192;File pcm=new File(dir,"input.pcm"),a=new File(dir,"a.wav"),b=new File(dir,"b.wav");
        try(DataOutputStream out=new DataOutputStream(new FileOutputStream(pcm))){
            for(int i=0;i<n;i++)for(int c=0;c<2;c++)out.writeInt(Integer.reverseBytes(Float.floatToIntBits(signal(i,c))));
        }
        Separator.run(valid,cfg,pcm,n,a,b,1,Separator.Quality.BALANCED,new AtomicBoolean(),(p,s)->{});
        if(a.length()!=44+4L*n||b.length()!=44+4L*n)throw new AssertionError("length");
        int max=0;try(RandomAccessFile r=new RandomAccessFile(a,"r");RandomAccessFile s=new RandomAccessFile(b,"r")){
            r.seek(44);s.seek(44);for(int i=0;i<n;i++)for(int c=0;c<2;c++){
                int x=Short.reverseBytes(r.readShort()),y=Short.reverseBytes(s.readShort());
                max=Math.max(max,Math.abs(Wav.pcm(signal(i,c))-x-y));
            }
        }
        if(max>2)throw new AssertionError("reconstruction "+max);
        System.out.println("PASS custom MDX identity probe and pipeline, frames="+n+" max_lsb="+max);
    }
    private static float signal(int i,int c){return (float)(.08*Math.sin(i*(c==0?.23:.31)));}
}
