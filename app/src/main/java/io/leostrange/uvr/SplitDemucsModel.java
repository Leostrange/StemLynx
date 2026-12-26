package io.leostrange.uvr;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Pinned nine-part export; weights remain external to the APK. */
final class SplitDemucsModel {
    static final String REVISION="d4d0bd9ccbf88a5b730646660b4e84242071cdd4";
    static final String SOURCE="https://huggingface.co/killameep/htdemucs-onnx-fp16-split/resolve/"+REVISION+"/";
    static final String MIRROR="https://github.com/Leostrange/StemLynx/releases/download/models-v1/";
    static final long[] SIZES={44613760L,17720413L,8068481L,15821252L,29948654L,2417393L,19577391L,552133L,34296866L};
    static final String[] SHA={"b410740122eb5d23c2edb9e5b06a62950bfab96b1478d9fcdda30b4686c59318","52c1d3c2695a40fbd25b6a96c077e60c55b0a5fac81fd6c2281da39454b0e41f","50ffc9f5404b0c958f9469f018af0b4a59d73e87aa9692d7cb7bcd606b5fdb58","1dc0b81fa09e9b2b25dbe2b8ae34f3538f4a3a6f9e54ccda5a90e0f06faff9fa","b2cf9ba16bbe78eae3991b2cd269de7543bcca1fc4e4743ccdc96d6c4781c621","f1ee1b1a092002bb9280b331b6bb0d5e79a1c80be0f1e35a696264777aa0ad52","21b51e19e6d16060d3901f2b154a510953c06a2a5b1b51a3f028a96ba363f876","ce0f625f19337f4ef5a9bdb5f09b65de5e83570aaab8a02465885992f22a87ab","2170192bca9998b4613cb009e54769cbcb285a49262b613551629f5f12d1bf88"};
    static final long SIZE=173016343L;
    static final int PARTS=9;
    static File folder(Context c){return new File(c.getFilesDir(),"demucs-lite");}
    static File part(File folder,int i){return new File(folder,"part"+i+".onnx");}
    static boolean present(File dir,int i){File f=part(dir,i);return f.isFile()&&f.length()==SIZES[i];}
    static int installedParts(Context c){int n=0;for(int i=0;i<PARTS;i++)if(present(folder(c),i))n++;return n;}
    static boolean installed(Context c){return installedParts(c)==PARTS;}
    static long missing(Context c){long n=0;for(int i=0;i<PARTS;i++)if(!present(folder(c),i))n+=SIZES[i];return n;}
    static boolean verified(File dir,int i)throws Exception{return present(dir,i)&&SHA[i].equals(ModelCatalog.sha256(part(dir,i)));}
    static void verify(File dir,AtomicBoolean stop)throws Exception{for(int i=0;i<PARTS;i++){AudioDecode.check(stop);if(!verified(dir,i))throw new IOException("HTDemucs Lite: повреждена часть "+(i+1)+". Удалите модель и скачайте заново.");}}
    static boolean remove(Context c){boolean ok=true;File dir=folder(c);for(int i=0;i<PARTS;i++){File f=part(dir,i);if(f.exists()&&!f.delete())ok=false;}return ok;}
    static long remaining(Context c){long n=0;for(int i=0;i<PARTS;i++)if(!present(folder(c),i))n+=ModelDownloadStore.remaining(c,SHA[i],SIZES[i]);return n;}
    static long partialBytes(Context c){long n=0;for(int i=0;i<PARTS;i++)if(!present(folder(c),i))n+=ResumableDownload.partial(ModelDownloadStore.part(c,SHA[i]),SIZES[i]);return n;}
    static void download(Context c,AtomicBoolean stop,Separator.Progress progress)throws Exception{
        synchronized(ModelDownloadStore.LOCK){
            File dir=folder(c);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Не удалось создать каталог");
            long completed=0;
            for(int i=0;i<PARTS;i++){
                AudioDecode.check(stop);
                if(!verified(dir,i)){
                    File tmp=ModelDownloadStore.ensure(c,SHA[i]);final int index=i;final long prior=completed;int[] last={-1};
                    ResumableDownload.download(MIRROR+"htdemucs-lite-part"+i+".onnx",SOURCE+"part"+i+".onnx",tmp,SIZES[i],SHA[i],stop,bytes->{int p=(int)((prior+bytes)*100/SIZE);if(p!=last[0]){last[0]=p;progress.update(p,"HTDemucs Lite · часть "+(index+1)+" / "+PARTS);}});
                    AudioDecode.check(stop);java.nio.file.Files.move(tmp.toPath(),part(dir,i).toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                completed+=SIZES[i];progress.update((int)(completed*100/SIZE),"HTDemucs Lite · "+(i+1)+" / "+PARTS+" частей");
            }
        }
    }
}
