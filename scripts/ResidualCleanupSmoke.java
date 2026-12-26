package io.leostrange.uvr;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Numerical/inference test on synthesized non-musical speech-like and stationary test signals. */
public class ResidualCleanupSmoke {
    static final int N=88200;
    static float voice(int i){
        double t=i/44100d;if(t<.08||t>1.8)return 0;
        double phase=2*Math.PI*(145*t+7*Math.sin(t*2.7));
        double env=Math.min(1,(t-.08)*30)*Math.min(1,(1.8-t)*30)*(.4+.6*Math.pow(Math.sin(t*9),2));
        double v=0;for(int k=1;k<=15;k++)v+=(Math.exp(-Math.pow((k-4)/2d,2))+.4*Math.exp(-Math.pow((k-10)/3d,2)))*Math.sin(phase*k)/k;
        return (float)(.11*env*v);
    }
    static float background(int i,int c){
        double t=i/44100d;return (float)(.06*Math.sin(2*Math.PI*(c==0?440:570)*t)+.04*Math.sin(2*Math.PI*(c==0?820:910)*t)+.02*Math.sin(2*Math.PI*62*t));
    }
    public static void main(String[] args)throws Exception{
        File model=new File(args[0]),dir=new File(args[1]);dir.mkdirs();
        String kind=args[2];boolean vocals=kind.equals("Vocals");
        ResidualCleanup.Mode mode=ResidualCleanup.Mode.valueOf(args[3]);Separator.Quality q=Separator.Quality.valueOf(args[4]);
        String hash=vocals?"53c4baf4d12c3e6c3831bb8f5b532b93":"55657dd70583b0fedfba5f67df11d711";
        if(!hash.equals(ModelConfig.hash(model)))throw new AssertionError("Wrong model");
        ModelConfig cfg=new ModelConfig(vocals?7680:6144,3072,256,vocals?1.043f:1.022f,kind);
        File pcm=new File(dir,"input.pcm"),a=new File(dir,"primary.wav"),b=new File(dir,"residual.wav");
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(pcm)))){
            for(int i=0;i<N;i++)for(int c=0;c<2;c++)out.writeInt(Integer.reverseBytes(Float.floatToIntBits(voice(i)+background(i,c))));
        }
        AtomicBoolean cleaned=new AtomicBoolean();
        Separator.run(model,cfg,pcm,N,a,b,2,q,mode,new AtomicBoolean(),(p,s)->{if(s.contains("Очистка инструментала"))cleaned.set(true);});
        if(cleaned.get()!=(mode!=ResidualCleanup.Mode.OFF))throw new AssertionError("Cleanup not executed");
        if(a.length()!=44+4L*N||b.length()!=44+4L*N)throw new AssertionError("Wrong WAV length");
        double corr=0,vpow=0,err=0,bpow=0;int max=0;
        try(RandomAccessFile r=new RandomAccessFile(a,"r");RandomAccessFile s=new RandomAccessFile(b,"r")){
            r.seek(44);s.seek(44);
            for(int i=0;i<N;i++)for(int c=0;c<2;c++){
                int x=Short.reverseBytes(r.readShort()),y=Short.reverseBytes(s.readShort());
                float expected=voice(i)+background(i,c);max=Math.max(max,Math.abs(Wav.pcm(expected)-x-y));
                double instrumental=(vocals?y:x)/32768d,v=voice(i),bg=background(i,c),e=instrumental-bg;
                corr+=e*v;vpow+=v*v;err+=e*e;bpow+=bg*bg;
            }
        }
        if(max>2)throw new AssertionError("Reconstruction "+max);
        System.out.printf(java.util.Locale.ROOT,"PASS %s %s %s frames=%d max_lsb=%d voice_projection=%.5f instrument_error_ratio=%.5f%n",kind,mode,q,N,max,Math.abs(corr/vpow),Math.sqrt(err/bpow));
    }
}
