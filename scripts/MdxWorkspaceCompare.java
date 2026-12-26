package io.leostrange.uvr;
import java.io.*;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
/** Desktop regression harness: compile Build 26 Separator/MultiSeparator renamed
 * LegacySeparator/LegacyMultiSeparator alongside this script. Uses synthetic PCM. */
public class MdxWorkspaceCompare {
    public static void main(String[] args)throws Exception{
        File modelDir=new File(args[0]),dir=new File(args[1]);dir.mkdirs();
        String[] names={"vocals","bass","drums"},sha={"9b7dcb9d878acb0f3e64ff3fd27750faae96577013f6d50f5996875bf4250713","b4b7080fe501d0bece62076c5d4eda4d6590c5207ed78ec84a57bac0740a061d","a6fecee758059b33ed99f6dabba297439b3e7cacfac4b1097bd324aff8052208"};
        File[] models=new File[3];for(int i=0;i<3;i++){models[i]=new File(modelDir,"kuielab_b_"+names[i]+".onnx");if(!sha[i].equals(ModelCatalog.sha256(models[i])))throw new AssertionError("Wrong SHA: "+names[i]);}
        System.out.println("Model SHA-256 verified");
        ModelConfig[] cfg={new ModelConfig(6144,2048,256,1.035f,"Vocals"),new ModelConfig(16384,2048,256,1.035f,"Bass"),new ModelConfig(4096,2048,128,1.035f,"Drums")};
        int frames=22050;File pcm=new File(dir,"input.pcm");try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(pcm)))){
            for(int i=0;i<frames;i++){float l=(float)(.09*Math.sin(i*.15)+.025*Math.cos(i*.21)),r=(float)(.11*Math.sin(i*.19));out.writeInt(Integer.reverseBytes(Float.floatToIntBits(l)));out.writeInt(Integer.reverseBytes(Float.floatToIntBits(r)));}
        }
        File[] legacy=new File[4],current=new File[4];for(int i=0;i<4;i++){legacy[i]=new File(dir,"legacy"+i+".wav");current[i]=new File(dir,"current"+i+".wav");}
        LegacyMultiSeparator.run(models,cfg,pcm,frames,legacy,dir,2,LegacySeparator.Quality.HIGH,new AtomicBoolean(),(p,s)->System.out.println("old "+p+" "+s));
        MultiSeparator.run(models,cfg,pcm,frames,current,dir,2,Separator.Quality.HIGH,new AtomicBoolean(),(p,s)->System.out.println("new "+p+" "+s));
        for(int i=0;i<4;i++){
            if(!Arrays.equals(Files.readAllBytes(legacy[i].toPath()),Files.readAllBytes(current[i].toPath())))throw new AssertionError("WAV differs: "+i);
            System.out.println("Exact WAV "+MultiSeparator.STEMS[i]+" bytes="+current[i].length());
        }
        long old=0;for(ModelConfig c:cfg)old+=12L*MdxWorkspace.values(c);long now=12L*MdxWorkspace.maxValues(cfg);
        System.out.println("PASS: HIGH kit four exact WAVs; spectral allocated bytes old="+old+" new="+now);
    }
}
