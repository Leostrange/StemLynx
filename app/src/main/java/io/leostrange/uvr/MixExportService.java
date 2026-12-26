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
    @Override public void onCreate(){super.onCreate();notices=getSystemService(NotificationManager.class);notices.createNotificationChannel(new NotificationChannel(CHANNEL,"Экспорт микса",NotificationManager.IMPORTANCE_LOW));}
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
            JobStore jobs=new JobStore(this);JobStore.Result r=jobs.result();float[] gains=intent.getFloatArrayExtra("gains");
            if(tree==null||r==null||!r.id.equals(state.snapshot().job)||jobs.state().busy()||SeparationService.activeId!=null||gains==null)throw new IOException("Исходные дорожки недоступны");
            wakeLock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"StemLynx:MixExport");wakeLock.setReferenceCounted(false);wakeLock.acquire(60L*60*1000);
            worker=new Thread(()->render(token,tree,release,r,gains,stop),"stem-mix-export");worker.start();
        }catch(Exception e){release(tree,release);finish(token,false,"Экспорт: "+message(e));}
        return START_NOT_STICKY;
    }
    private void render(String token,Uri tree,int release,JobStore.Result r,float[] gains,AtomicBoolean stop){
        Uri dest=null;boolean success=false;String text;
        try{
            MixRenderer.check(stop);
            Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
            String base=r.source.replaceFirst("\\.[^.]+$","").replaceAll("[^\\p{L}\\p{N}._ -]","_").trim();
            if(base.isEmpty())base="audio";if(base.length()>100)base=base.substring(0,100);
            dest=DocumentsContract.createDocument(getContentResolver(),parent,"audio/wav",base+"_mix.wav");
            if(dest==null)throw new IOException("Не удалось создать WAV");
            long clipped;
            try(OutputStream out=getContentResolver().openOutputStream(dest,"w")){
                if(out==null)throw new IOException("Файл не открыт");
                clipped=MixRenderer.render(r.files,r.frames,gains,out,stop,p->{state.update(token,p);notifyProgress();});
            }
            MixRenderer.check(stop);success=true;
            text=clipped==0?"Микс экспортирован · WAV 44,1 кГц / 16 бит":"Микс экспортирован · ограничено "+clipped+" отсчётов. Для устранения перегруза уменьшите громкость.";
        }catch(Exception e){
            text=stop.get()?"Экспорт отменён":"Ошибка экспорта: "+message(e);
            if(dest!=null)try{if(!DocumentsContract.deleteDocument(getContentResolver(),dest))text+=". Неполный файл не удалён.";}catch(Exception ignored){text+=". Неполный файл не удалён.";}
        }finally{release(tree,release);}
        final boolean ok=success;final String result=text;main.post(()->finish(token,ok,result));
    }
    private void release(Uri tree,int flags){if(tree!=null&&flags!=0)try{getContentResolver().releasePersistableUriPermission(tree,flags);}catch(Exception ignored){}}
    private String message(Exception e){return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
    private long notified;
    private synchronized void notifyProgress(){
        long now=SystemClock.elapsedRealtime();MixExportState.Snapshot s=state.snapshot();if(!s.busy||now-notified<250&&!s.cancelling)return;notified=now;
        try{notices.notify(NOTICE,notice(true,s.message,s.progress));}catch(RuntimeException ignored){}
    }
    private Notification notice(boolean running,String text,int p){
        Intent i=new Intent(this,MixerActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open=PendingIntent.getActivity(this,4303,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(running?android.R.drawable.stat_sys_download:android.R.drawable.stat_sys_download_done).setContentTitle("StemLynx · Экспорт микса").setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setOnlyAlertOnce(true).setOngoing(running).setAutoCancel(!running).setContentIntent(open).setVisibility(Notification.VISIBILITY_PRIVATE);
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
