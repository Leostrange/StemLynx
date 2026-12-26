package io.leostrange.uvr;

import android.content.*;
import android.net.Uri;

/** Android Intent bridge for the durable request journal. */
final class RecoveryRequest {
    static RecoveryPlan freeze(Intent i){
        int mode=i.getBooleanExtra("demucs",false)?(i.getBooleanExtra("splitDemucs",false)?3:2):i.getBooleanExtra("four",false)?1:0;
        return new RecoveryPlan(i.getStringExtra("source"),i.getDataString(),i.getStringExtra("model"),mode,i.getIntExtra("quality",1),i.getIntExtra("threads",0),i.getIntExtra("cleanup",0),i.getBooleanExtra("reference",true),i.getBooleanExtra("xnnpack",false),i.getStringArrayExtra("batch_inputs"),i.getStringArrayExtra("batch_names"),i.getIntArrayExtra("batch_acquired"),i.getIntExtra("batch_tree_grant",0),i.getIntExtra("batch_format",0),i.getBooleanExtra("batch_history",false),i.getIntExtra("resource",0),i.getIntExtra("backendMode",i.getBooleanExtra("xnnpack",false)?1:0));
    }
    static Intent intent(Context c,String id,RecoveryPlan p,int completed){
        Intent i=new Intent(c,SeparationService.class).setAction(SeparationService.START).setData(Uri.parse(p.data)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra("job",id).putExtra("source",p.source).putExtra("four",p.mode==1).putExtra("demucs",p.mode>=2).putExtra("splitDemucs",p.mode==3)
                .putExtra("model",p.model).putExtra("quality",p.quality).putExtra("threads",p.threads).putExtra("cleanup",p.cleanup).putExtra("resource",p.resource).putExtra("reference",p.reference).putExtra("xnnpack",p.xnnpack).putExtra("backendMode",p.backendMode);
        if(p.batch())i.putExtra("batch_inputs",p.inputs).putExtra("batch_names",p.names).putExtra("batch_acquired",p.acquired).putExtra("batch_tree_grant",p.treeGrant).putExtra("batch_format",p.format).putExtra("batch_history",p.history).putExtra("batch_start",completed);
        return i;
    }
    static void release(Context c,RecoveryPlan p){
        if(p!=null&&p.batch()){BatchRequest.releaseInputs(c,p.inputs,p.acquired);BatchRequest.release(c,Uri.parse(p.data),p.treeGrant);}
    }
}
