package io.leostrange.uvr;

import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class ExportCodec {
    static long encode(File[] files,long frames,float[] gains,OutputStream output,ExportFormat format,AtomicBoolean stop,MixRenderer.Progress progress)throws IOException{
        try{return encode(files,frames,MixDsp.Spec.neutral(gains),output,format,stop,progress);}catch(IllegalArgumentException|NullPointerException e){throw new IOException("Некорректные дорожки",e);}
    }
    static long encode(File[] files,long frames,MixDsp.Spec spec,OutputStream output,ExportFormat format,AtomicBoolean stop,MixRenderer.Progress progress)throws IOException{
        try{return encode(files,MixRange.full(frames),spec,output,format,stop,progress);}catch(IllegalArgumentException e){throw new IOException("Некорректная длина",e);}
    }
    static long encode(File[] files,MixRange range,MixDsp.Spec spec,OutputStream output,ExportFormat format,AtomicBoolean stop,MixRenderer.Progress progress)throws IOException{
        if(output==null)throw new IOException("Файл не открыт");
        if(format==ExportFormat.WAV)return MixRenderer.render(files,range,spec,output,stop,progress);
        if(format==ExportFormat.FLAC)return MixRenderer.renderPcm(files,range,spec,new FlacWriter(output),stop,progress);
        try(Mp3Writer mp3=new Mp3Writer(output,format.bitrate)){return MixRenderer.renderPcm(files,range,spec,mp3,stop,progress);}
    }
}
