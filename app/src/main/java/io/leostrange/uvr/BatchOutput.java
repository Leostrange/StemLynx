package io.leostrange.uvr;

import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/** One output directory per completed input; never modifies existing documents. */
final class BatchOutput {
    static void write(Context c,Uri tree,JobStore.Result r,int index,ExportFormat f,AtomicBoolean stop,MixRenderer.Progress progress)throws IOException{
        Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        MixRenderer.check(stop);
        Uri folder=DocumentsContract.createDocument(c.getContentResolver(),parent,DocumentsContract.Document.MIME_TYPE_DIR,BatchPlan.folderName(r.source,index,r.id));
        if(folder==null)throw new IOException("Не удалось создать папку результата");
        ArrayList<Uri> created=new ArrayList<>();boolean done=false;
        try{
            for(int i=0;i<r.files.length;i++){
                MixRenderer.check(stop);final int position=i;
                Uri dest=DocumentsContract.createDocument(c.getContentResolver(),folder,f.mime,r.stems[i].replaceAll("[^A-Za-z0-9_-]","_")+"."+f.extension);
                if(dest==null)throw new IOException("Не удалось создать дорожку");
                created.add(dest);
                try(OutputStream out=c.getContentResolver().openOutputStream(dest,"w")){
                    if(out==null)throw new IOException("Файл не открыт");
                    ExportCodec.encode(new File[]{r.files[i]},r.frames,new float[]{1},out,f,stop,p->progress.update((position*100+p)/r.files.length));
                }
            }
            MixRenderer.check(stop);done=true;
        }finally{
            if(!done){
                for(Uri d:created)try{DocumentsContract.deleteDocument(c.getContentResolver(),d);}catch(Exception ignored){}
                try{DocumentsContract.deleteDocument(c.getContentResolver(),folder);}catch(Exception ignored){}
            }
        }
    }
}
