package io.leostrange.uvr;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class ModelMemorySmoke {
 public static void main(String[] args)throws Exception{
  File model=new File(args[0]),dir=new File(args[1]);dir.mkdirs();
  if(!ModelConfig.hash(model).equals(args[2]))throw new AssertionError("wrong model");
  ModelConfig cf=new ModelConfig(Integer.parseInt(args[3]),Integer.parseInt(args[4]),Integer.parseInt(args[5]),Float.parseFloat(args[6]),args[7]);
  File pcm=new File(dir,"input.pcm"),a=new File(dir,"primary.wav"),b=new File(dir,"residual.wav");int frames=22050;
  try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(pcm)))){
   for(int i=0;i<frames;i++){out.writeInt(Integer.reverseBytes(Float.floatToIntBits((float)(.05*Math.sin(i*.15)))));out.writeInt(Integer.reverseBytes(Float.floatToIntBits((float)(.05*Math.sin(i*.21)))));}
  }
  Separator.run(model,cf,pcm,frames,a,b,2,Separator.Quality.FAST,new AtomicBoolean(),(v,s)->{});
  if(a.length()!=44+4L*frames||b.length()!=44+4L*frames)throw new AssertionError("wrong output");
  System.out.println("PASS "+args[2]);
 }
}
