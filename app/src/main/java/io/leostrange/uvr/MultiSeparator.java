package io.leostrange.uvr;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Three independent MDX estimates; Other is the exact residual in float PCM. */
final class MultiSeparator {
    static final String[] STEMS={"Vocals","Bass","Drums","Other"};
    static void run(File[] models,ModelConfig[] configs,File mix,long length,File[] outputs,File tempDir,
                    int threads,Separator.Quality quality,AtomicBoolean stop,Separator.Progress progress)throws Exception{
        run(models,configs,mix,length,outputs,tempDir,threads,quality,false,stop,progress);
    }
    static void run(File[] models,ModelConfig[] configs,File mix,long length,File[] outputs,File tempDir,
                    int threads,Separator.Quality quality,boolean xnnpack,AtomicBoolean stop,Separator.Progress progress)throws Exception{
        if(models.length!=3||configs.length!=3||outputs.length!=4)throw new IllegalArgumentException();
        File[] raw=new File[3];
        MdxWorkspace workspace=new MdxWorkspace(MdxWorkspace.maxValues(configs),quality.denoise);
        try{
            for(int i=0;i<3;i++){
                if(!STEMS[i].equalsIgnoreCase(configs[i].stem))throw new IOException("Неподходящая модель "+STEMS[i]);
                raw[i]=File.createTempFile("stem-"+i+"-",".pcm",tempDir);
                int index=i;
                try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(raw[i]),65536))){
                    Separator.runToSink(models[i],configs[i],mix,length,threads,quality,ResidualCleanup.Mode.OFF,xnnpack,stop,
                            (p,s)->progress.update(index*30+p*30/100,STEMS[index]+" · "+s),
                            (l,r,ml,mr)->{out.writeInt(Integer.reverseBytes(Float.floatToIntBits(l)));out.writeInt(Integer.reverseBytes(Float.floatToIntBits(r)));},workspace);
                }
                if(raw[i].length()!=length*8)throw new IOException("Неполная дорожка "+STEMS[i]);
                AudioDecode.check(stop);
            }
            progress.update(90,"Проверка уровня четырёх дорожек…");
            float peak=peak(mix,raw,length,stop);
            float gain=peak>1f?.9999f/peak:1f;
            progress.update(95,"Запись четырёх дорожек…");
            render(mix,raw,outputs,length,gain,stop);
            progress.update(100,gain<1f?"Готово · общий уровень нормализован":"Готово");
        }finally{for(File f:raw)if(f!=null)f.delete();}
    }
    static DataInputStream open(File f)throws IOException{return new DataInputStream(new BufferedInputStream(new FileInputStream(f),65536));}
    static float read(DataInputStream s)throws IOException{return Float.intBitsToFloat(Integer.reverseBytes(s.readInt()));}
    static float peak(File mix,File[] raw,long length,AtomicBoolean stop)throws Exception{
        float max=0;
        try(DataInputStream m=open(mix);DataInputStream v=open(raw[0]);DataInputStream b=open(raw[1]);DataInputStream d=open(raw[2])){
            for(long i=0;i<length*2;i++){
                if((i&8191)==0)AudioDecode.check(stop);
                float x=read(m),a=read(v),bass=read(b),dr=read(d),other=x-a-bass-dr;
                if(!Float.isFinite(other))throw new IOException("Некорректные данные модели");
                max=Math.max(max,Math.max(Math.abs(x),Math.max(Math.abs(other),Math.max(Math.abs(a),Math.max(Math.abs(bass),Math.abs(dr))))));
            }
        }
        return max;
    }
    static void render(File mix,File[] raw,File[] outputs,long length,float gain,AtomicBoolean stop)throws Exception{
        try(DataInputStream m=open(mix);DataInputStream v=open(raw[0]);DataInputStream b=open(raw[1]);DataInputStream d=open(raw[2]);
            Wav vw=new Wav(outputs[0]);Wav bw=new Wav(outputs[1]);Wav dw=new Wav(outputs[2]);Wav ow=new Wav(outputs[3])){
            for(long i=0;i<length;i++){
                if((i&4095)==0)AudioDecode.check(stop);
                float ml=read(m),mr=read(m),vl=read(v),vr=read(v),bl=read(b),br=read(b),dl=read(d),dr=read(d);
                vw.add(vl*gain,vr*gain);bw.add(bl*gain,br*gain);dw.add(dl*gain,dr*gain);
                ow.add((ml-vl-bl-dl)*gain,(mr-vr-br-dr)*gain);
            }
        }
    }
}
