package io.leostrange.uvr;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Owns the inference lifetime, independent of any visible Activity. */
public final class SeparationService extends Service {
    static final String START="io.leostrange.uvr.START_SEPARATION",CANCEL="io.leostrange.uvr.CANCEL_SEPARATION";
    static final String CHANNEL="separation_processing";
    private static final int RUN_NOTIFICATION=4101,RESULT_NOTIFICATION=4102;
    static volatile String activeId;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean stop=new AtomicBoolean();private volatile boolean destroyed,workerInFlight;
    private final Handler main=new Handler(Looper.getMainLooper());
    private JobStore jobs;private NotificationManager notifications;private volatile PowerManager.WakeLock wakeLock;
    private String currentId,source="Аудио";private int currentStartId;
    private long lastNotify,jobStarted,totalGap;
    private int latestProgress;
    private String latestStatus="Подготовка…";
    private boolean hasStatus;
    @Override public void onCreate(){
        super.onCreate();jobs=new JobStore(this);notifications=getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Разделение аудио",NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Ход локального разделения аудио");notifications.createNotificationChannel(channel);
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null){stopSelf(startId);return START_NOT_STICKY;}
        String id=intent.getStringExtra("job");
        if(CANCEL.equals(intent.getAction())){
            if(currentId!=null)currentStartId=startId;
            if(id!=null&&id.equals(currentId)){requestCancel();}
            else if(currentId==null)stopSelf(startId);
            return START_NOT_STICKY;
        }
        if(!START.equals(intent.getAction())||!JobStore.validId(id)){stopSelf(startId);return START_NOT_STICKY;}
        if(currentId!=null){
            currentStartId=startId;
            if(!currentId.equals(id))jobs.finish(id,JobLifecycle.FAILED,"Уже выполняется другая задача");
            return START_NOT_STICKY;
        }
        currentId=id;currentStartId=startId;activeId=id;source=intent.getStringExtra("source");
        if(source==null||source.isEmpty())source="Аудио";
        stop.set(false);lastNotify=0;jobStarted=SystemClock.elapsedRealtime();totalGap=0;latestProgress=0;latestStatus="Подготовка…";hasStatus=false;
        try{
            Notification n=runningNotification(id,source,0,"Подготовка…");
            if(Build.VERSION.SDK_INT>=35)startForeground(RUN_NOTIFICATION,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING);
            else if(Build.VERSION.SDK_INT>=29)startForeground(RUN_NOTIFICATION,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(RUN_NOTIFICATION,n);
            if(!jobs.start(id))throw new IOException("Задача больше неактивна");
            PowerManager power=getSystemService(PowerManager.class);
            wakeLock=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"StemLynx:Separation");wakeLock.setReferenceCounted(false);
            // Owned by this active service; released on completion, failure, timeout or destruction.
            wakeLock.acquire();
            final Intent request=new Intent(intent);final String inputName=source;
            workerInFlight=true;
            worker.execute(()->{try{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_FOREGROUND);}catch(RuntimeException ignored){}try{runJob(id,inputName,request);}finally{workerInFlight=false;if(destroyed&&id.equals(activeId))activeId=null;}});
        }catch(Exception e){
            workerInFlight=false;
            jobs.finish(id,JobLifecycle.FAILED,"Не удалось запустить фоновую обработку: "+message(e));
            finishService(id,false,"Ошибка запуска");
        }
        return START_NOT_STICKY;
    }
    private void runJob(String id,String inputName,Intent request){
        if(request.hasExtra("batch_inputs")){runBatch(id,request);return;}
        boolean completed=false;String terminal="Обработка завершена";
        try{
            JobStore.Result r=processItem(id,inputName,request,jobs.ensureFolder(id),(p,t)->progress(id,p,t));
            AudioDecode.check(stop);
            completed=jobs.complete(id,inputName,r.stems,r.frames);
            if(!completed)throw new IOException("Задача была прервана");
            terminal="Дорожки готовы к прослушиванию и экспорту";
        }catch(Throwable e){
            if(jobs.recoverCompleted(id)){completed=true;terminal="Дорожки восстановлены и готовы к экспорту";}
            else{terminal=stop.get()?"Обработка отменена":"Ошибка: "+message(e);
                jobs.finish(id,stop.get()?JobLifecycle.CANCELLED:JobLifecycle.FAILED,terminal);}
        }finally{
            if(!completed&&!jobs.preserveCompleted(id))jobs.deleteDirectory(id);
            jobs.cleanupRecovery(id);
            final boolean ok=completed;final String text=terminal;
            main.post(()->finishService(id,ok,text));
        }
    }
    private JobStore.Result processItem(String id,String inputName,Intent request,File dir,Separator.Progress report)throws Exception{
        File pcm=null;RunDiagnostics trace=null;ComputeStore tune=null;String tuneKey=null;ComputeTuning.Sample tuneSample=null;boolean pendingTrial=false;
        try{
            Uri input=request.getData();if(input==null)throw new IOException("Не выбран файл");
            boolean four=request.getBooleanExtra("four",false),demucs=request.getBooleanExtra("demucs",false),splitDemucs=demucs&&request.getBooleanExtra("splitDemucs",false);
            int requestedThreads=request.getIntExtra("threads",0),resource=request.getIntExtra("resource",0);
            ActivityManager.MemoryInfo initialMemory=RunDiagnostics.memory(this);
            int initialThreads=CpuProfile.chooseDevice(requestedThreads,Runtime.getRuntime().availableProcessors(),initialMemory.availMem,demucs,splitDemucs,initialMemory.lowMemory,resource,ComputeStore.thermal(this),ComputeStore.powerSave(this));
            int q=Math.max(0,Math.min(Separator.Quality.values().length-1,request.getIntExtra("quality",1)));
            Separator.Quality quality=Separator.Quality.values()[q];
            trace=new RunDiagnostics(this,splitDemucs?"HTDemucs Lite":demucs?"HTDemucs":four?"Kuielab B":"MDX-Net",demucs?Math.min(initialThreads,4):initialThreads,quality.name(),this::wakeHeld,gap->heartbeat(id,gap));
            final RunDiagnostics log=trace;
            log.event("worker_priority="+android.os.Process.getThreadPriority(android.os.Process.myTid())+" requested_priority="+android.os.Process.THREAD_PRIORITY_FOREGROUND+" fgs_type="+(Build.VERSION.SDK_INT>=35?"mediaProcessing":"dataSync")+" target_sdk="+getApplicationInfo().targetSdkVersion,true);
            log.event("cpu_profile="+(requestedThreads==0?"auto":"manual")+" requested="+requestedThreads+" preflight="+initialThreads+" resource="+(resource==1?"economy":"auto"),true);
            report.update(0,"Проверка моделей…");
            ModelStore models=new ModelStore(this,AppSettings.prefs(this));List<ModelStore.Entry> entries=models.list();
            ModelStore.Entry chosen=null;ModelStore.Entry[] kit=null;
            if(demucs){
                if(splitDemucs){if(!SplitDemucsModel.installed(this))throw new IOException("HTDemucs Lite не установлен");SplitDemucsModel.verify(SplitDemucsModel.folder(this),stop);}
                else{if(!DemucsModel.installed(this))throw new IOException("HTDemucs не установлен");DemucsModel.verify(DemucsModel.file(this));}
                checkDemucsMemory(splitDemucs);
            }else if(four){kit=AppSettings.kit(entries);for(ModelStore.Entry e:kit){if(e==null)throw new IOException("Не установлен полный набор четырёх дорожек");ModelStore.verifyEntry(e);AudioDecode.check(stop);}}
            else{
                String requested=request.getStringExtra("model");
                for(ModelStore.Entry e:entries)if(e.id.equals(requested)){chosen=e;break;}
                if(chosen==null)throw new IOException("Выбранная модель недоступна");
                if(chosen.custom()){
                    if(!CustomMdx.ram(initialMemory.availMem,initialMemory.lowMemory))throw new IOException("Пользовательская модель требует от 2 ГиБ доступной ОЗУ");
                    
                    log.event("custom_mdx fft="+chosen.config.fft+" freq="+chosen.config.freq+" frames="+chosen.config.frames+" stem="+chosen.config.stem,true);
                }
                ModelStore.verifyEntry(chosen);AudioDecode.check(stop);
            }
            pcm=new File(dir,"mix.pcm");
            File[] out=new File[(four||demucs)?4:2];for(int i=0;i<out.length;i++)out[i]=new File(dir,"stem"+i+".wav");
            report.update(0,"Декодирование аудио…");log.event("decode",true);long samples=AudioDecode.decode(this,input,pcm,stop);AudioDecode.check(stop);
            log.event("decoded frames="+samples,true);
            if(samples>0xffffffd0L/4)throw new IOException("Аудиофайл слишком длинный для WAV");
            long required=ModelRequirements.outputBytes(samples,out.length,four&&!demucs);
            if(dir.getUsableSpace()<required+32L*1024*1024)throw new IOException("Недостаточно места для дорожек");
            if(demucs)checkDemucsMemory(splitDemucs);
            ActivityManager.MemoryInfo inferenceMemory=RunDiagnostics.memory(this);
            if(chosen!=null&&chosen.custom()&&!CustomMdx.ram(inferenceMemory.availMem,inferenceMemory.lowMemory))throw new IOException("Недостаточно ОЗУ для пользовательской модели");
            final int thermal=ComputeStore.thermal(this);final boolean powerSave=ComputeStore.powerSave(this);
            final int threads=chosen!=null&&!chosen.custom()
                ?CpuProfile.chooseMdxDevice(requestedThreads,Runtime.getRuntime().availableProcessors(),inferenceMemory.availMem,inferenceMemory.lowMemory,resource,thermal,powerSave)
                :CpuProfile.chooseDevice(requestedThreads,Runtime.getRuntime().availableProcessors(),inferenceMemory.availMem,demucs,splitDemucs,inferenceMemory.lowMemory,resource,thermal,powerSave);
            log.event("inference_threads="+threads+" low_memory="+inferenceMemory.lowMemory+" thermal="+thermal+" power_save="+powerSave,true);
            Separator.Progress callback=(v,s)->{if(!stop.get()){log.event("progress="+v+"%",false);report.update(v,s);}};
            final int backendMode=request.getIntExtra("backendMode",request.getBooleanExtra("xnnpack",false)?1:0);
            final boolean supported=!demucs&&backendMode!=ComputeTuning.CPU&&ComputeStore.xnnpackAvailable();
            final boolean safe=ComputeTuning.safe(inferenceMemory.availMem,inferenceMemory.lowMemory,thermal,powerSave,resource,samples);
            boolean decision=false;
            if(!demucs){
                tune=new ComputeStore(this);
                int cleaning=four?0:ResidualCleanup.effective(ResidualCleanup.Mode.at(request.getIntExtra("cleanup",0)),chosen.config.stem).ordinal();
                tuneKey=ComputeTuning.key(four?"kuielab-b":chosen.custom()?chosen.id+":"+CustomMdx.encode(chosen.config):chosen.id,q,cleaning,threads,samples);
                tuneSample=tune.read(tuneKey);
                // Interrupted native trial is not silently repeated by Auto.
                if(tuneSample.pending){tuneSample=tuneSample.fail();tune.write(tuneKey,tuneSample,true);}
                decision=ComputeTuning.choose(backendMode,false,supported,safe,tuneSample);
                log.event("backend_history cpu_samples="+tuneSample.cpuCount+" xnnpack_samples="+tuneSample.xCount+" blocked="+tuneSample.blocked+" auto_safe="+safe,true);
                if(decision){
                    pendingTrial=tune.write(tuneKey,tuneSample.begin(),true);
                    if(!pendingTrial&&backendMode==ComputeTuning.AUTO)decision=false;
                }
            }
            final boolean useXnnpack=decision;
            log.event("backend_requested="+(backendMode==2?"AUTO":backendMode==1?"XNNPACK":"CPU")+" backend_attempt="+(useXnnpack?"XNNPACK+CPU":"CPU")+" xnnpack_available="+(demucs||backendMode==0?"not_checked":Boolean.toString(supported)),true);
            final File inputPcm=pcm;
            long inferenceStart=SystemClock.elapsedRealtime();boolean usedXnnpack=false;
            String[] stems;
            if(demucs){
                if(splitDemucs)SplitDemucsSeparator.run(SplitDemucsModel.folder(this),pcm,samples,out,threads,quality,stop,callback,(allocated,peak)->log.event("lite_arena_allocated_bytes="+allocated+" peak_live_slot_bytes="+peak,true));else DemucsSeparator.run(DemucsModel.file(this),pcm,samples,out,threads,quality,stop,callback);stems=DemucsSeparator.STEMS.clone();
            }else if(four){
                File[] paths=new File[3];ModelConfig[] configs=new ModelConfig[3];
                for(int i=0;i<3;i++){paths[i]=kit[i].file;configs[i]=kit[i].config;}
                usedXnnpack=BackendPolicy.run(useXnnpack,stop,x->MultiSeparator.run(paths,configs,inputPcm,samples,out,dir,threads,quality,x,stop,callback),()->{log.event("backend_fallback=CPU",true);report.update(0,"Повтор на CPU…");});
                stems=MultiSeparator.STEMS.clone();
            }else{
                ResidualCleanup.Mode cleanup=ResidualCleanup.effective(ResidualCleanup.Mode.at(request.getIntExtra("cleanup",0)),chosen.config.stem);
                log.event("residual_cleanup="+cleanup.name(),true);
                final ModelStore.Entry model=chosen;
                usedXnnpack=BackendPolicy.run(useXnnpack,stop,x->Separator.run(model.file,model.config,inputPcm,samples,out[0],out[1],threads,quality,cleanup,x,stop,callback,log),()->{log.event("backend_fallback=CPU",true);report.update(0,"Повтор на CPU…");});
                stems=new String[]{chosen.config.stem,chosen.config.other()};
            }
            long inferenceMs=SystemClock.elapsedRealtime()-inferenceStart;
            log.event(String.format(java.util.Locale.ROOT,"backend_completed=%s inference_ms=%d audio_seconds=%.3f real_time_factor=%.3f",usedXnnpack?"XNNPACK+CPU (partition not measured)":"CPU",inferenceMs,samples/44100d,inferenceMs/1000d/(samples/44100d)),true);
            AudioDecode.check(stop);
            for(File f:out)if(!Wav.valid(f,samples))throw new IOException("Результат записан не полностью");
            if(tune!=null){
                // Fallback timing includes a failed attempt and must never train CPU.
                ActivityManager.MemoryInfo endMemory=RunDiagnostics.memory(this);
                int endThermal=ComputeStore.thermal(this);
                boolean validTiming=safe&&!log.timingContaminated()&&!endMemory.lowMemory&&endThermal>=0&&endThermal<2&&!ComputeStore.powerSave(this);
                if(useXnnpack&&!usedXnnpack)tuneSample=tuneSample.fail();
                else if(validTiming)tuneSample=tuneSample.record(usedXnnpack,inferenceMs/(samples/44100d));
                else if(useXnnpack&&backendMode==ComputeTuning.AUTO&&!log.timingContaminated())tuneSample=tuneSample.fail();
                else tuneSample=tuneSample.cancel();
                log.event("backend_measurement="+(validTiming&&(!useXnnpack||usedXnnpack)?"recorded":"skipped")+" cpu_samples="+tuneSample.cpuCount+" xnnpack_samples="+tuneSample.xCount+" blocked="+tuneSample.blocked,true);
                tune.write(tuneKey,tuneSample,pendingTrial);pendingTrial=false;
            }
            boolean keepReference=request.getBooleanExtra("reference",true)&&(!request.hasExtra("batch_inputs")||request.getBooleanExtra("batch_history",false));
            if(keepReference){
                if(dir.getUsableSpace()>=44L+samples*4+32L*1024*1024){
                    report.update(99,"Подготовка оригинала для сравнения…");
                    try{ReferenceWave.write(pcm,new File(dir,ReferenceWave.NAME),samples,stop);log.event("comparison_reference=saved",true);}
                    catch(IOException e){AudioDecode.check(stop);log.event("comparison_reference=unavailable",true);}
                }else log.event("comparison_reference=low_space",true);
            }
            AudioDecode.check(stop);
            log.event("complete",true);
            return new JobStore.Result(id,inputName,stems,out,samples);
        }catch(Exception|Error e){
            if(trace!=null)trace.event(stop.get()?"cancelled":"failed "+e.getClass().getSimpleName(),true);
            throw e;
        }finally{
            if(pendingTrial&&tune!=null)try{tune.write(tuneKey,stop.get()?tuneSample.cancel():tuneSample.fail(),true);}catch(RuntimeException ignored){}
            if(trace!=null)try{trace.close();}catch(RuntimeException ignored){}
            if(pcm!=null)pcm.delete();
        }
    }
    private void runBatch(String id,Intent request){
        int[] completed={0};int total=0;boolean success=false;String terminal;
        try{
            String[] inputs=request.getStringArrayExtra("batch_inputs"),names=request.getStringArrayExtra("batch_names");
            Uri tree=request.getData();
            if(inputs==null||names==null||inputs.length!=names.length||inputs.length<2||inputs.length>BatchPlan.MAX_FILES||tree==null)throw new IOException("Некорректная очередь");
            total=inputs.length;final int count=total;int resume=request.getIntExtra("batch_start",0);completed[0]=resume;
            ExportFormat format=ExportFormat.at(request.getIntExtra("batch_format",0));
            BatchPlan.executeFrom(count,resume,stop,i->{
                final int index=i;
                final String prefix="Файл "+(i+1)+" / "+count+" · ";
                Intent item=new Intent(request).setData(Uri.parse(inputs[i]));
                try{
                    JobStore.Result r=processItem(id,names[i],item,jobs.ensureFolder(id),(p,t)->progress(id,BatchPlan.progress(index,count,p,0),prefix+t));
                    BatchOutput.write(this,tree,r,index,format,stop,p->progress(id,BatchPlan.progress(index,count,100,p),prefix+"Экспорт…"));
                    if(jobs.recovery()!=null&&!jobs.checkpoint(id,index+1))throw new IOException("Не удалось сохранить прогресс очереди");
                    completed[0]=index+1;
                    if(request.getBooleanExtra("batch_history",false))jobs.archiveBatch(id,r);
                }finally{jobs.deleteDirectory(id);}
            },n->completed[0]=n);
            success=true;terminal="Пакет готов · "+completed[0]+" / "+total+" аудиофайлов";
        }catch(Throwable e){
            terminal=(stop.get()?"Очередь отменена":"Очередь остановлена: "+message(e))+" · сохранено "+completed[0]+" / "+total;
        }finally{
            jobs.deleteDirectory(id);
        }
        jobs.finish(id,success?JobLifecycle.DONE:stop.get()?JobLifecycle.CANCELLED:JobLifecycle.FAILED,terminal);
        jobs.cleanupRecovery(id);
        final boolean ok=success;final String text=terminal;
        main.post(()->finishService(id,ok,text));
    }
    private void checkDemucsMemory(boolean split)throws IOException{
        ActivityManager.MemoryInfo m=RunDiagnostics.memory(this);
        if(!(split?ModelRequirements.splitDemucsAvailable(m.availMem,m.lowMemory):ModelRequirements.demucsAvailable(m.availMem,m.lowMemory)))throw new IOException((split?"HTDemucs Lite: требуется 2":"HTDemucs: требуется 4")+" ГиБ доступной ОЗУ. Сейчас "+RunDiagnostics.memoryText(this));
    }
    private String message(Throwable e){return e.getMessage()!=null?e.getMessage():e.getClass().getSimpleName();}
    private boolean wakeHeld(){PowerManager.WakeLock w=wakeLock;return w!=null&&w.isHeld();}
    private static String duration(long ms){long sec=Math.max(0,ms/1000);return String.format(java.util.Locale.ROOT,"%d:%02d:%02d",sec/3600,(sec/60)%60,sec%60);}
    private synchronized void heartbeat(String id,long gap){
        if(!id.equals(activeId)||stop.get()||!hasStatus)return;
        if(gap>0)totalGap+=gap;
        publishProgress(id,latestProgress,latestStatus);
    }
    private synchronized void progress(String id,int p,String text){
        if(!id.equals(activeId)||stop.get())return;
        latestProgress=p;latestStatus=text;hasStatus=true;
        long now=SystemClock.elapsedRealtime();
        if(p>0&&p<100&&now-lastNotify<350)return;
        publishProgress(id,p,text);
    }
    private void publishProgress(String id,int p,String text){
        long now=SystemClock.elapsedRealtime();lastNotify=now;
        String status=text+" · прошло "+duration(now-jobStarted);
        if(totalGap>0)status+=" · паузы суммарно "+duration(totalGap);
        jobs.update(id,p,status);
        try{notifications.notify(RUN_NOTIFICATION,runningNotification(id,source,p,status));}catch(RuntimeException ignored){}
    }
    private void requestCancel(){
        stop.set(true);
        if(currentId!=null){
            JobStore.State s=jobs.state();jobs.update(currentId,s.progress,"Отмена после текущей операции…");
            try{notifications.notify(RUN_NOTIFICATION,runningNotification(currentId,source,s.progress,"Отмена…"));}catch(RuntimeException ignored){}
        }
    }
    private PendingIntent openApp(){
        Intent i=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this,41,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification runningNotification(String id,String title,int progress,String status){
        Intent cancel=new Intent(this,SeparationService.class).setAction(CANCEL).putExtra("job",id);
        PendingIntent action=PendingIntent.getService(this,42,cancel,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("StemLynx · "+title).setContentText(status).setOnlyAlertOnce(true).setOngoing(true)
            .setProgress(100,Math.max(0,Math.min(100,progress)),progress==0).setContentIntent(openApp())
            .setVisibility(Notification.VISIBILITY_PRIVATE).addAction(new Notification.Action.Builder(null,"Отменить",action).build());
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }
    private void finishService(String id,boolean ok,String text){
        if(!id.equals(currentId))return;
        currentId=null;activeId=null;releaseWakeLock();
        stopForeground(STOP_FOREGROUND_REMOVE);
        try{
            Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(ok?android.R.drawable.stat_sys_download_done:android.R.drawable.stat_notify_error)
                .setContentTitle(ok?"StemLynx · Готово":"StemLynx · Обработка").setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(openApp()).setVisibility(Notification.VISIBILITY_PRIVATE).build();
            notifications.notify(RESULT_NOTIFICATION,n);
        }catch(RuntimeException ignored){}
        stopSelf(currentStartId);
    }
    private void releaseWakeLock(){if(wakeLock!=null){try{if(wakeLock.isHeld())wakeLock.release();}catch(RuntimeException ignored){}wakeLock=null;}}
    @Override public void onTimeout(int startId,int fgsType){
        if(currentId!=null){jobs.finish(currentId,JobLifecycle.INTERRUPTED,"Система ограничила длительность фоновой обработки. Можно повторить задачу.");stop.set(true);}
        releaseWakeLock();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    @Override public void onDestroy(){
        destroyed=true;if(currentId!=null)jobs.finish(currentId,JobLifecycle.INTERRUPTED,"Фоновая обработка была прервана. Можно повторить задачу.");
        stop.set(true);if(!worker.shutdownNow().isEmpty())workerInFlight=false;
        if(currentId!=null){if(!workerInFlight&&currentId.equals(activeId))activeId=null;currentId=null;}
        releaseWakeLock();super.onDestroy();
    }
}

