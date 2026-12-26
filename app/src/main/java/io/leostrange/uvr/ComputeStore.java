package io.leostrange.uvr;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;

/** Only anonymous model/configuration timing measurements; no source identifiers. */
final class ComputeStore {
    private final SharedPreferences prefs;
    ComputeStore(Context context){prefs=context.getSharedPreferences("compute_tuning_v29",Context.MODE_PRIVATE);}
    ComputeTuning.Sample read(String key){return ComputeTuning.Sample.decode(prefs.getString(key,""));}
    boolean write(String key,ComputeTuning.Sample sample,boolean synchronous){
        SharedPreferences.Editor e=prefs.edit(); if(!prefs.contains(key)&&prefs.getAll().size()>=96){
            for(String old:prefs.getAll().keySet()){e.remove(old);break;}
        }
        e.putString(key,sample.encode());
        if(synchronous)return e.commit();e.apply();return true;
    }
    static int thermal(Context c){
        if(Build.VERSION.SDK_INT<29)return -1;
        try{PowerManager p=c.getSystemService(PowerManager.class);return p==null?-1:p.getCurrentThermalStatus();}catch(RuntimeException e){return -1;}
    }
    static boolean powerSave(Context c){
        PowerManager p=c.getSystemService(PowerManager.class);return p!=null&&p.isPowerSaveMode();
    }
    static boolean xnnpackAvailable(){
        try{return ai.onnxruntime.OrtEnvironment.getAvailableProviders().contains(ai.onnxruntime.OrtProvider.XNNPACK);}
        catch(LinkageError|RuntimeException e){return false;}
    }
}
