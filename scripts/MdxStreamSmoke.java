package io.leostrange.uvr;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Native cancellation and multi-window integrity on synthetic PCM. */
public class MdxStreamSmoke {
    public static void main(String[] args)throws Exception{
        File model=new File(args[0]),dir=new File(args[1]);dir.mkdirs();
        if(!ModelConfig.hash(model).equals("4910e7827f335048bdac11fa967772f9"))throw new AssertionError("model hash");
        boolean cancel=args.length>2&&args[2].equals("cancel");
        ModelConfig cfg=new ModelConfig(4096,2048,128,1.035f,"Drums");
        int n=220500;File pcm=new File(dir,"input.pcm"), a=new File(dir,"a.wav"),b=new File(dir,"b.wav");
        try(DataOutputStream data=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(pcm)))){
            for(int i=0;i<n;i++)for(int c=0;c<2;c++)data.writeInt(Integer.reverseBytes(Float.floatToIntBits(signal(i,c))));
        }
        AtomicBoolean stop=new AtomicBoolean(),armed=new AtomicBoolean();
        try{
            Separator.run(model,cfg,pcm,n,a,b,2,Separator.Quality.FAST,stop,(v,s)->{
                if(cancel&&s.contains("фрагмент")&&armed.compareAndSet(false,true)){
                    Thread t=new Thread(()->{try{Thread.sleep(150);stop.set(true);}catch(InterruptedException ignored){}});
                    t.setDaemon(true);t.start();
                }
            });
            if(cancel)throw new AssertionError("Cancellation not observed");
        }catch(Exception e){
            if(!cancel||!stop.get())throw e;
            if(a.length()!=44||b.length()!=44)throw new AssertionError("Committed samples after cancellation");
            System.out.println("CANCEL PASS "+e.getClass().getName());return;
        }
        if(a.length()!=44+4L*n||b.length()!=44+4L*n)throw new AssertionError("Length mismatch");
        int max=0;long energy=0;
        try(RandomAccessFile r=new RandomAccessFile(a,"r");RandomAccessFile q=new RandomAccessFile(b,"r")){
            r.seek(44);q.seek(44);
            for(int i=0;i<n;i++)for(int c=0;c<2;c++){
                int x=Short.reverseBytes(r.readShort()),y=Short.reverseBytes(q.readShort());
                energy+=Math.abs(x);max=Math.max(max,Math.abs(Wav.pcm(signal(i,c))-x-y));
            }
        }
        if(max>2||energy==0)throw new AssertionError("reconstruction "+max);
        System.out.println("STREAM PASS "+n+" frames, max reconstruction error "+max+" LSB");
    }
    static float signal(int i,int c){return (float)(.1*Math.sin(i*(c==0?.15:.21)));}
}
