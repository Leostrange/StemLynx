package io.leostrange.uvr;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** User-selected SAF destination, independent of the mixer activity. */
public final class MixExportService extends Service {
    static final String START="mix.EXPORT",CANCEL="mix.CANCEL_EXPORT";
    private static final String CHANNEL="mix_export";private static final int NOTICE=4301,RESULT=4302;
    private final MixExportState state=MixExportState.INSTANCE;
    private final Handler main=new Handler(Looper.getMainLooper());
    private NotificationManager notices;private String active;private int startId;private PowerManager.WakeLock wakeLock;private Thread worker;
    @Override public void onCreate(){super.onCreate();notices=getSystemService(NotificationManager.class);notices.createNotificationChannel(new NotificationChannel(CHANNEL,"Экспорт аудио",NotificationManager.IMPORTANCE_LOW));}
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent==null){if(active==null)stopSelf(id);return START_NOT_STICKY;}
        String token=intent.getStringExtra("token");
        if(CANCEL.equals(intent.getAction())){if(state.cancel(token)&&active!=null){startId=id;notifyProgress();}else if(active==null)stopSelf(id);return START_NOT_STICKY;}
        if(active!=null)return START_NOT_STICKY;
        AtomicBoolean stop=state.cancellation(token);
        if(!START.equals(intent.getAction())||stop==null){stopSelf(id);return START_NOT_STICKY;}
        active=token;startId=id;Uri tree=intent.getData();
        int release=intent.getIntExtra("release",0);
        try{
            if(Build.VERSION.SDK_INT>=29)startForeground(NOTICE,notice(true,"Подготовка экспорта…",0),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);else startForeground(NOTICE,notice(true,"Подготовка экспорта…",0));
            JobStore jobs=new JobStore(this);JobStore.Result r=jobs.result();float[] gains=intent.getFloatArrayExtra("gains");boolean[] selected=intent.getBooleanArrayExtra("selected");ExportFormat format=ExportFormat.at(intent.getIntExtra("format",0));
            if(tree==null||r==null||!r.id.equals(state.snapshot().job)||jobs.state().busy()||SeparationService.activeId!=null||(gains==null)==(selected==null)||gains!=null&&gains.length!=r.files.length||selected!=null&&selected.length!=r.files.length)throw new IOException("Исходные дорожки недоступны");
            MixDsp.Spec spec=null;
            if(selected==null){float[] pan=intent.getFloatArrayExtra("pan"),eq=intent.getFloatArrayExtra("eq");spec=pan==null&&eq==null?MixDsp.Spec.neutral(gains):new MixDsp.Spec(gains,pan,eq,intent.getLongExtra("fadeIn",0),intent.getLongExtra("fadeOut",0),intent.getIntExtra("compressor",0),intent.getBooleanExtra("limiter",false),intent.hasExtra("param")?intent.getFloatArrayExtra("param"):ParametricEq.defaults(gains.length));}
            final MixDsp.Spec frozen=spec;
            final MixRange range=selected==null?new MixRange(intent.getLongExtra("rangeStart",0),intent.getLongExtra("rangeEnd",r.frames),r.frames,intent.getBooleanExtra("normalize",false)):MixRange.full(r.frames);
            wakeLock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"StemLynx:MixExport");wakeLock.setReferenceCounted(false);wakeLock.acquire(60L*60*1000);
            worker=new Thread(()->render(token,tree,release,r,frozen,selected,format,range,stop),"stem-mix-export");worker.start();
        }catch(Exception e){release(tree,release);finish(token,false,"Экспорт: "+message(e));}
        return START_NOT_STICKY;
    }
    private void render(String token,Uri tree,int release,JobStore.Result r,MixDsp.Spec spec,boolean[] selected,ExportFormat format,MixRange range,AtomicBoolean stop){
        Uri dest=null;boolean success=false;String text;int completed=0;long clipped=0;
        try{
            MixRenderer.check(stop);
            Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
            String base=r.source.replaceFirst("\\.[^.]+$","").replaceAll("[^\\p{L}\\p{N}._ -]","_").trim();
            if(base.isEmpty())base="audio";if(base.length()>100)base=base.substring(0,100);
            int total=selected==null?1:0;if(selected!=null)for(boolean x:selected)if(x)total++;
            if(total==0)throw new IOException("Дорожки не выбраны");
            final int count=total;
            for(int i=0;i<(selected==null?1:r.files.length);i++){
                if(selected!=null&&!selected[i])continue;
                MixRenderer.check(stop);String suffix=selected==null?(range.fragment()?"mix_fragment":"mix"):r.stems[i].replaceAll("[^A-Za-z0-9_-]","_");
                dest=DocumentsContract.createDocument(getContentResolver(),parent,format.mime,base+"_"+suffix+"."+format.extension);
                if(dest==null)throw new IOException("Не удалось создать файл "+format.extension);
                final int index=completed;
                try(OutputStream out=getContentResolver().openOutputStream(dest,"w")){
                    if(out==null)throw new IOException("Файл не открыт");
                    clipped+=ExportCodec.encode(selected==null?r.files:new File[]{r.files[i]},range,selected==null?spec:MixDsp.Spec.neutral(new float[]{1}),out,format,stop,p->{state.update(token,(index*100+p)/count,range.normalize&&p<50?"Анализ пиков…":null);notifyProgress();});
                }
                MixRenderer.check(stop);completed++;dest=null;
            }
            success=true;text=(selected==null?(range.fragment()?"Фрагмент экспортирован":"Микс экспортирован"):"Экспортировано дорожек: "+completed)+" · "+format.label;
            if(range.normalize)text+=" · пиковая нормализация";
            if(clipped>0)text+=". Ограничено "+clipped+" отсчётов; уменьшите громкость.";
        }catch(Exception|LinkageError e){
            text=stop.get()?"Экспорт отменён":"Ошибка экспорта: "+message(e);
            if(dest!=null)try{if(!DocumentsContract.deleteDocument(getContentResolver(),dest))text+=". Неполный файл не удалён.";}catch(Exception ignored){text+=". Неполный файл не удалён.";}
            if(completed>0)text+=". Сохранено готовых файлов: "+completed;
        }finally{release(tree,release);}
        final boolean ok=success;final String result=text;main.post(()->finish(token,ok,result));
    }
    private void release(Uri tree,int flags){if(tree!=null&&flags!=0)try{getContentResolver().releasePersistableUriPermission(tree,flags);}catch(Exception ignored){}}
    private String message(Throwable e){return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
    private long notified;
    private synchronized void notifyProgress(){
        long now=SystemClock.elapsedRealtime();MixExportState.Snapshot s=state.snapshot();if(!s.busy||now-notified<250&&!s.cancelling)return;notified=now;
        try{notices.notify(NOTICE,notice(true,s.message,s.progress));}catch(RuntimeException ignored){}
    }
    private Notification notice(boolean running,String text,int p){
        Intent i=new Intent(this,MixerActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open=PendingIntent.getActivity(this,4303,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(running?android.R.drawable.stat_sys_download:android.R.drawable.stat_sys_download_done).setContentTitle("StemLynx · Экспорт аудио").setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setOnlyAlertOnce(true).setOngoing(running).setAutoCancel(!running).setContentIntent(open).setVisibility(Notification.VISIBILITY_PRIVATE);
        if(running){PendingIntent cancel=PendingIntent.getService(this,4304,new Intent(this,MixExportService.class).setAction(CANCEL).putExtra("token",active),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);b.setProgress(100,p,false).addAction(new Notification.Action.Builder(null,"Отменить",cancel).build());}
        return b.build();
    }
    private void finish(String token,boolean ok,String text){
        if(!token.equals(active))return;
        state.finish(token,ok,text);active=null;worker=null;releaseWake();
        stopForeground(STOP_FOREGROUND_REMOVE);
        try{notices.notify(RESULT,notice(false,text,100));}catch(RuntimeException ignored){}
        stopSelf(startId);
    }
    private void releaseWake(){if(wakeLock!=null){if(wakeLock.isHeld())wakeLock.release();wakeLock=null;}}
    @Override public void onTimeout(int id,int type){if(active!=null)state.cancel(active);if(worker!=null)worker.interrupt();releaseWake();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
    @Override public void onDestroy(){if(active!=null)state.cancel(active);if(worker!=null)worker.interrupt();releaseWake();super.onDestroy();}
}
