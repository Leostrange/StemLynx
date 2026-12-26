package io.leostrange.uvr;
import android.app.Activity;
import android.content.*;
import android.net.Uri;

/** Shared folder permission and foreground-start handling for stem and mix export. */
final class AudioExportRequest {
    static String start(Activity activity,String job,Intent data,float[] gains,boolean[] selected,ExportFormat format){
        return startInternal(activity,job,data,gains,selected,format,null,null);
    }
    static String startMix(Activity activity,String job,Intent data,MixDsp.Spec spec,ExportFormat format){
        return startMix(activity,job,data,spec,format,null);
    }
    static String startMix(Activity activity,String job,Intent data,MixDsp.Spec spec,ExportFormat format,MixRange range){
        return startInternal(activity,job,data,spec==null?null:spec.gains,null,format,spec,range);
    }
    private static String startInternal(Activity activity,String job,Intent data,float[] gains,boolean[] selected,ExportFormat format,MixDsp.Spec spec,MixRange range){
        JobStore jobs=new JobStore(activity);JobStore.Result r=jobs.result();
        if(data==null||data.getData()==null||job==null||r==null||!job.equals(r.id)||jobs.state().busy()||SeparationService.activeId!=null)return "Исходные дорожки изменились";
        if((gains==null)==(selected==null)||gains!=null&&gains.length!=r.files.length||selected!=null&&selected.length!=r.files.length)return "Неверный выбор дорожек";
        if(range!=null&&(range.total!=r.frames||selected!=null))return "Некорректный диапазон";
        if(selected!=null){boolean any=false;for(boolean x:selected)any|=x;if(!any)return "Выберите дорожки";}
        MixExportState exports=MixExportState.INSTANCE;String token=exports.begin(job,selected==null);if(token==null)return "Уже выполняется экспорт";
        Uri tree=data.getData();int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION),held=0,release=0;
        try{
            for(UriPermission permission:activity.getContentResolver().getPersistedUriPermissions())if(tree.equals(permission.getUri())){
                if(permission.isReadPermission())held|=Intent.FLAG_GRANT_READ_URI_PERMISSION;
                if(permission.isWritePermission())held|=Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
            }
            if(flags!=0){activity.getContentResolver().takePersistableUriPermission(tree,flags);release=flags&~held;}
        }catch(SecurityException ignored){}
        Intent start=new Intent(activity,MixExportService.class).setAction(MixExportService.START).setData(tree).addFlags(flags)
            .putExtra("token",token).putExtra("gains",gains).putExtra("selected",selected).putExtra("format",format.ordinal()).putExtra("release",release);
        if(spec!=null)start.putExtra("pan",spec.pan).putExtra("eq",spec.eq).putExtra("fadeIn",spec.fadeIn).putExtra("fadeOut",spec.fadeOut).putExtra("compressor",spec.compressor).putExtra("limiter",spec.limiter).putExtra("param",spec.param);
        if(range!=null)start.putExtra("rangeStart",range.start).putExtra("rangeEnd",range.end).putExtra("normalize",range.normalize);
        try{activity.startForegroundService(start);}catch(Exception e){
            if(release!=0)try{activity.getContentResolver().releasePersistableUriPermission(tree,release);}catch(Exception ignored){}
            String message="Не удалось запустить экспорт: "+e.getMessage();exports.finish(token,false,message);return message;
        }
        return null;
    }
    static Intent folder(){return new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);}
}
