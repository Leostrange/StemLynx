package io.leostrange.uvr;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class SplitDemucsSmoke{
    public static void main(String[] args)throws Exception{
        File model=new File(args[0]),dir=new File(args[1]);dir.mkdirs();int n=Integer.parseInt(args[2]);
        File pcm=new File(dir,"input.pcm");try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(pcm)))){
            for(int i=0;i<n;i++){float x=(float)(.05*Math.sin(i*.15));out.writeInt(Integer.reverseBytes(Float.floatToIntBits(x)));out.writeInt(Integer.reverseBytes(Float.floatToIntBits(x*.8f)));}
        }
        AtomicBoolean stop=new AtomicBoolean(),armed=new AtomicBoolean();boolean cancel=args.length>3&&args[3].equals("cancel");
        SplitDemucsModel.verify(model,stop);
        File[] files=new File[4];for(int i=0;i<4;i++)files[i]=new File(dir,DemucsSeparator.STEMS[i]+".wav");
        try{
            SplitDemucsSeparator.run(model,pcm,n,files,2,Separator.Quality.HIGH,stop,(p,s)->{
                System.out.println(p+" "+s);if(cancel&&s.contains("этап")&&armed.compareAndSet(false,true)){
                    Thread t=new Thread(()->{try{Thread.sleep(150);stop.set(true);}catch(InterruptedException ignored){}});t.setDaemon(true);t.start();
                }
            });
            if(cancel)throw new AssertionError("Cancellation not observed");
        }catch(Exception e){if(!cancel||!stop.get())throw e;System.out.println("CANCEL PASS "+e.getClass().getName());return;}
        for(File f:files){if(f.length()!=44+4L*n)throw new AssertionError("Wrong length "+f);long energy=0;try(RandomAccessFile r=new RandomAccessFile(f,"r")){r.seek(44);while(r.getFilePointer()<r.length())energy+=Math.abs(Short.reverseBytes(r.readShort()));}if(energy==0)throw new AssertionError("Zero energy "+f);}
        System.out.println("PASS "+n+" frames four nonzero WAVs");
    }
}
