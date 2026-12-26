package io.leostrange.uvr;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class DemucsModel {
    static final String NAME="htdemucs_fp16weights.onnx";
    static final long MIN_AVAILABLE_RAM=ModelRequirements.DEMUCS_MIN_AVAILABLE;
    static final long SIZE=165612636L;
    static final String SHA="d05c269d0178d2a72ad484b10b11dd370193fc923201c3b27a99f848745db70a";
    static final String SOURCE="https://huggingface.co/StemSplitio/htdemucs-onnx/resolve/d54ed9eb60e258ea82131c6ee14578628816456a/"+NAME;
    static final String MIRROR="https://github.com/Leostrange/StemLynx/releases/download/models-v1/"+NAME;
    static File file(Context c){return new File(new File(c.getFilesDir(),"demucs"),NAME);}
    static boolean installed(Context c){File f=file(c);return f.isFile()&&f.length()==SIZE;}
    static void verify(File f)throws Exception{
        if(f.length()!=SIZE||!SHA.equals(ModelCatalog.sha256(f)))throw new IOException("Контрольная сумма HTDemucs не совпадает");
    }
    static long remaining(Context c){return ModelDownloadStore.remaining(c,SHA,SIZE);}
    static void download(Context c,AtomicBoolean stop,Separator.Progress progress)throws Exception{
        synchronized(ModelDownloadStore.LOCK){
            File dest=file(c),dir=dest.getParentFile();
            if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Не удалось создать каталог");
            File tmp=ModelDownloadStore.ensure(c,SHA);int[] last={-1};
            ResumableDownload.download(MIRROR,SOURCE,tmp,SIZE,SHA,stop,bytes->{int p=(int)(100*bytes/SIZE);if(p!=last[0]){last[0]=p;progress.update(p,"HTDemucs · "+p+"%");}});
            AudioDecode.check(stop);
            java.nio.file.Files.move(tmp.toPath(),dest.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
