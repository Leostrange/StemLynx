package io.leostrange.uvr;

import android.content.*;
import android.net.Uri;
import java.io.IOException;

/** Acquire only missing grants; release only grants acquired for this queue. */
final class BatchRequest {
    static int hold(Context c,Uri uri,int required)throws IOException{
        int previously=0;
        for(UriPermission p:c.getContentResolver().getPersistedUriPermissions())if(uri.equals(p.getUri())){
            if(p.isReadPermission())previously|=Intent.FLAG_GRANT_READ_URI_PERMISSION;
            if(p.isWritePermission())previously|=Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        }
        int missing=required&~previously;
        if(missing!=0)try{c.getContentResolver().takePersistableUriPermission(uri,missing);}
        catch(SecurityException e){throw new IOException("Хранилище не предоставило длительный доступ к файлу или папке",e);}
        return missing;
    }
    static void release(Context c,Uri uri,int flags){
        if(uri!=null&&flags!=0)try{c.getContentResolver().releasePersistableUriPermission(uri,flags);}catch(Exception ignored){}
    }
    static void releaseInputs(Context c,String[] inputs,int[] acquired){
        if(inputs==null||acquired==null)return;
        for(int i=0;i<Math.min(inputs.length,acquired.length);i++)if(inputs[i]!=null)release(c,Uri.parse(inputs[i]),acquired[i]);
    }
    static void release(Context c,Intent request){
        releaseInputs(c,request.getStringArrayExtra("batch_inputs"),request.getIntArrayExtra("batch_acquired"));
        release(c,request.getData(),request.getIntExtra("batch_tree_grant",0));
    }
}
