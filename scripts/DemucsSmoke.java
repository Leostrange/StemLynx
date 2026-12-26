package io.leostrange.uvr;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class DemucsSmoke {
    public static void main(String[] args)throws Exception{
        File dir=new File(args[1]);dir.mkdirs();File pcm=new File(dir,"input.pcm");
        int frames=args.length>2?Integer.parseInt(args[2]):44100;
        Separator.Quality quality=args.length>3?Separator.Quality.valueOf(args[3]):Separator.Quality.BALANCED;
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(pcm)))){
            for(int i=0;i<frames;i++){float x=(float)(0.05*Math.sin(2*Math.PI*437*i/44100.0));out.writeInt(Integer.reverseBytes(Float.floatToIntBits(x)));out.writeInt(Integer.reverseBytes(Float.floatToIntBits(x*.8f)));}
        }
        File[] files=new File[4];for(int i=0;i<4;i++)files[i]=new File(dir,DemucsSeparator.STEMS[i]+".wav");
        AtomicBoolean stop=new AtomicBoolean(),armed=new AtomicBoolean();
        boolean cancel=args.length>4&&"cancel".equals(args[4]);
        try{
            DemucsSeparator.run(new File(args[0]),pcm,frames,files,2,quality,stop,(p,s)->{
                System.out.println(p+" "+s);
                if(cancel&&s.contains("фрагмент")&&armed.compareAndSet(false,true)){
                    Thread t=new Thread(()->{try{Thread.sleep(1500);}catch(InterruptedException ignored){}stop.set(true);});t.setDaemon(true);t.start();
                }
            });
            if(cancel)throw new AssertionError("Cancellation not observed");
        }catch(Exception e){
            if(!cancel||!stop.get())throw e;
            System.out.println("CANCEL PASS: "+e.getClass().getName());return;
        }
        for(File f:files){if(f.length()!=44+frames*4L)throw new AssertionError(f);System.out.println(f.getName()+" "+f.length());}
        System.out.println("PASS");
    }
}
