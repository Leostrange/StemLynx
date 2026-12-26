package io.leostrange.uvr;

import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class ExportCodec {
    static long encode(File[] files,long frames,float[] gains,OutputStream output,ExportFormat format,AtomicBoolean stop,MixRenderer.Progress progress)throws IOException{
        if(output==null)throw new IOException("Файл не открыт");
        if(format==ExportFormat.WAV)return MixRenderer.render(files,frames,gains,output,stop,progress);
        if(format==ExportFormat.FLAC)return MixRenderer.renderPcm(files,frames,gains,new FlacWriter(output),stop,progress);
        try(Mp3Writer mp3=new Mp3Writer(output,format.bitrate)){return MixRenderer.renderPcm(files,frames,gains,mp3,stop,progress);}
    }
}
