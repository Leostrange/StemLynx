package io.leostrange.uvr;

import de.sciss.jump3r.mp3.*;
import de.sciss.jump3r.mpg.*;
import de.sciss.jump3r.mpg.Interface;
import java.io.*;

/** Low-level jump3r/LAME PCM encoder, no javax.sound or Android-specific encoder required. */
final class Mp3Writer implements MixRenderer.PcmSink,AutoCloseable {
    private final OutputStream output;private final int bitrate;
    private final Lame lame=new Lame();private LameGlobalFlags flags;
    private final int[] left=new int[MixRenderer.BLOCK],right=new int[MixRenderer.BLOCK];
    private final byte[] encoded=new byte[MixRenderer.BLOCK*2+7200];
    Mp3Writer(OutputStream output,int bitrate){this.output=output;this.bitrate=bitrate;}
    public void begin(long frames)throws IOException{
        GainAnalysis ga=new GainAnalysis();BitStream bs=new BitStream();Presets p=new Presets();QuantizePVT qp=new QuantizePVT();Quantize q=new Quantize();VBRTag vbr=new VBRTag();Version ver=new Version();ID3Tag id3=new ID3Tag();Reservoir rv=new Reservoir();Takehiro tak=new Takehiro();
        MPGLib mpg=new MPGLib();Interface intf=new Interface();Common common=new Common();
        lame.setModules(ga,bs,p,qp,q,vbr,ver,id3,mpg);bs.setModules(ga,mpg,ver,vbr);id3.setModules(bs,ver);p.setModules(lame);q.setModules(bs,rv,qp,tak);qp.setModules(tak,rv,lame.enc.psy);rv.setModules(bs);tak.setModules(qp);vbr.setModules(lame,bs,ver);mpg.setModules(intf,common);intf.setModules(vbr,common);
        flags=lame.lame_init();flags.num_samples=(int)frames;flags.num_channels=2;flags.in_samplerate=44100;flags.out_samplerate=44100;flags.mode=MPEGMode.JOINT_STEREO;
        flags.VBR=VbrMode.vbr_off;flags.brate=bitrate;flags.quality=2;flags.write_id3tag_automatic=false;flags.bWriteVbrTag=false;flags.findReplayGain=false;
        id3.id3tag_init(flags);if(lame.lame_init_params(flags)<0)throw new IOException("Не удалось запустить MP3-кодировщик");
    }
    public void write(short[] pcm,int count)throws IOException{
        int frames=count/2;for(int i=0;i<frames;i++){left[i]=pcm[2*i]<<16;right[i]=pcm[2*i+1]<<16;}
        int n=lame.lame_encode_buffer_int(flags,left,right,frames,encoded,0,encoded.length);
        if(n<0)throw new IOException("Ошибка MP3: "+n);output.write(encoded,0,n);
    }
    public void finish()throws IOException{
        int n=lame.lame_encode_flush(flags,encoded,0,encoded.length);if(n<0)throw new IOException("Ошибка завершения MP3: "+n);
        output.write(encoded,0,n);output.flush();
    }
    @Override public void close(){if(flags!=null){lame.lame_close(flags);flags=null;}}
}
