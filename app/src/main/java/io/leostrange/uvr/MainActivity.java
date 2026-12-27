package io.leostrange.uvr;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends BaseUiActivity {
    private static final int AUDIO=11,FOLDER=13,NOTIFICATIONS=14,BATCH_AUDIO=15,BATCH_FOLDER=16;
    private SharedPreferences prefs;private JobStore jobs;private Uri audio;
    private ModelStore.Entry selectedModel;private List<ModelStore.Entry> entries=new ArrayList<>();private boolean four,demucs,splitDemucs,ready;
    private JobStore.Result result;private String shownResultId,pendingExportId;private boolean[] exportSelection,pendingExportSelection;private int pendingExportFormat;
    private String[] batchInputs,batchNames;private int[] batchAcquired;private int batchFormat;private boolean batchHistory;
    private TextView audioLabel,summary,status,percentage,resultTitle;private Button pick,start,cancel,save,configure,mixer,batch,retry,discard;
    private ProgressBar progress;private LinearLayout resultCard,trackList,jobPanel;private boolean visibleForProcessing,processingScreenHeld;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){syncJob();handler.postDelayed(this,450);}};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);prefs=AppSettings.prefs(this);jobs=new JobStore(this);
        String savedAudio=prefs.getString("audioUri",null);if(savedAudio!=null)audio=Uri.parse(savedAudio);
        LinearLayout root=root();header(root,"StemLynx","Настройки  ›",()->openSettings());
        LinearLayout input=card(root);input.addView(label("Аудиофайл",19,fg,true));
        audioLabel=label(audio==null?"Файл не выбран":prefs.getString("audioName","Аудио"),15,muted,false);input.addView(audioLabel);
        pick=button("Выбрать аудио",false);input.addView(pick);pick.setOnClickListener(v->chooseAudio());
        spacer(root,14);
        LinearLayout operation=card(root);operation.addView(label("Разделение",19,fg,true));
        summary=label("",14,muted,false);operation.addView(summary);
        configure=button("Открыть каталог моделей",false);operation.addView(configure);configure.setOnClickListener(v->startActivity(new Intent(this,ModelCatalogActivity.class)));
        start=button("Разделить аудио",true);operation.addView(start);start.setOnClickListener(v->confirmHeavyMode());
        batch=button("Пакетное разделение",false);operation.addView(batch);batch.setOnClickListener(v->chooseBatchFormat());
        jobPanel=column();spacer(jobPanel,14);
        LinearLayout statusRow=row();status=label("",13,muted,false);statusRow.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        percentage=label("",14,accent,true);statusRow.addView(percentage,new LinearLayout.LayoutParams(-2,-2));jobPanel.addView(statusRow,new LinearLayout.LayoutParams(-1,-2));
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);jobPanel.addView(progress,new LinearLayout.LayoutParams(-1,dp(12)));
        cancel=button("Отменить обработку",false);jobPanel.addView(cancel);cancel.setOnClickListener(v->{MixExportState.Snapshot e=MixExportState.INSTANCE.snapshot();if(e.busy){MixExportState.INSTANCE.cancel(e.token);syncJob();}else cancelJob();});retry=button("Восстановить задачу",true);jobPanel.addView(retry);retry.setOnClickListener(v->retryJob());
        discard=button("Удалить незавершённую задачу",false);jobPanel.addView(discard);discard.setOnClickListener(v->{UiMenus.confirm(this,"Удалить сохранённое задание?","Готовые дорожки и ранее экспортированные файлы останутся.","Удалить",true,()->{jobs.discardRecovery();syncJob();},null,null);});operation.addView(jobPanel);
        spacer(root,14);
        resultCard=card(root);resultTitle=label("Результат",19,fg,true);resultCard.addView(resultTitle);
        trackList=column();resultCard.addView(trackList,new LinearLayout.LayoutParams(-1,-2));spacer(resultCard,8);
        mixer=button("Открыть микшер",true);resultCard.addView(mixer);mixer.setOnClickListener(v->startActivity(new Intent(this,MixerActivity.class)));
        save=button("Экспортировать дорожки",false);resultCard.addView(save);save.setOnClickListener(v->chooseExport());
        resultCard.setVisibility(View.GONE);
        Button history=button("История результатов  ›",false);root.addView(history);history.setOnClickListener(v->startActivity(new Intent(this,HistoryActivity.class)));
        loadSettings();syncJob();if(state!=null){batchInputs=state.getStringArray("batchInputs");batchNames=state.getStringArray("batchNames");batchAcquired=state.getIntArray("batchAcquired");batchFormat=state.getInt("batchFormat");batchHistory=state.getBoolean("batchHistory");pendingExportId=state.getString("pendingExportId");pendingExportSelection=state.getBooleanArray("pendingExportSelection");pendingExportFormat=state.getInt("pendingExportFormat");}if(state!=null&&result!=null&&result.id.equals(state.getString("exportId"))){boolean[] saved=state.getBooleanArray("exportSelection");if(saved!=null&&saved.length==result.stems.length)exportSelection=saved;}
    }
    @Override protected void onStart(){super.onStart();visibleForProcessing=true;jobs.reconcile(SeparationService.activeId);handler.removeCallbacks(tick);handler.post(tick);}
    @Override protected void onResume(){super.onResume();loadSettings();}
    @Override protected void onStop(){visibleForProcessing=false;updateProcessingScreen(false);handler.removeCallbacks(tick);super.onStop();}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);loadSettings();syncJob();}
    private void openSettings(){startActivity(new Intent(this,SettingsActivity.class));}
    private String demucsSummary="";private long lastMemoryRefresh;
    private void updateDemucsAvailability(){
        if(!demucs)return;
        android.app.ActivityManager.MemoryInfo m=RunDiagnostics.memory(this);
        boolean installed=splitDemucs?SplitDemucsModel.installed(this):DemucsModel.installed(this);ready=installed&&(splitDemucs?ModelRequirements.splitDemucsAvailable(m.availMem,m.lowMemory):ModelRequirements.demucsAvailable(m.availMem,m.lowMemory));
        summary.setText(demucsSummary+"\n"+(installed?(ready?"":"Недостаточно ОЗУ · ")+String.format(java.util.Locale.ROOT,"%.1f / %d ГиБ доступно",m.availMem/1073741824d,splitDemucs?2:4):"Модель не установлена"));
        lastMemoryRefresh=android.os.SystemClock.elapsedRealtime();
    }
    private void loadSettings(){
        try{
            ModelStore store=new ModelStore(this,prefs);store.migrate();entries=store.list();
            selectedModel=AppSettings.selected(entries,prefs.getString("selectedModel",""));
            four=AppSettings.mode(prefs)==1;splitDemucs=AppSettings.mode(prefs)==3;demucs=AppSettings.mode(prefs)>=2;ready=demucs?(splitDemucs?SplitDemucsModel.installed(this):DemucsModel.installed(this)):four?AppSettings.kitReady(entries):selectedModel!=null;
            String name=splitDemucs?"4 дорожки · HTDemucs Lite (эксперимент)":demucs?"4 дорожки · HTDemucs (эксперимент)":four?"4 дорожки · Kuielab B":selectedModel==null?"2 дорожки · модель не выбрана":"2 дорожки · "+selectedModel.name.replaceFirst("\\.onnx$","");
            summary.setText(name+"\n"+(demucs?AppSettings.DEMUCS_QUALITY:AppSettings.QUALITY)[AppSettings.quality(prefs)]+(!four&&!demucs&&selectedModel!=null&&ResidualCleanup.supports(selectedModel.config.stem)&&AppSettings.cleanup(prefs)>0?"\nОчистка вокала: "+AppSettings.CLEANUP[AppSettings.cleanup(prefs)]:""));
            if(demucs){demucsSummary=summary.getText().toString();updateDemucsAvailability();}
            if(AppSettings.resource(prefs)==1){summary.append("\nПрофиль ресурсов: экономный · 1 поток");if(demucs)demucsSummary+="\nПрофиль ресурсов: экономный · 1 поток";}
            configure.setText("Открыть каталог моделей");
        }catch(Exception e){ready=false;summary.setText("Модели недоступны: "+e.getMessage());}
        syncJob();
    }
    private void updateProcessingScreen(boolean busy){
        boolean keep=visibleForProcessing&&busy&&prefs!=null&&prefs.getBoolean("keepProcessingScreen",false);
        if(keep==processingScreenHeld)return;
        processingScreenHeld=keep;
        if(keep)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void syncJob(){
        if(jobs==null||status==null)return;
        jobs.reconcile(SeparationService.activeId);
        JobStore.State s=jobs.state();boolean busy=s.busy()||SeparationService.activeId!=null;
        updateProcessingScreen(busy);
        MixExportState.Snapshot mixExport=MixExportState.INSTANCE.snapshot();boolean mixing=mixExport.busy;
        if(demucs&&!busy&&android.os.SystemClock.elapsedRealtime()-lastMemoryRefresh>=2000)updateDemucsAvailability();
        {
            boolean visible=busy||JobLifecycle.retryable(s.status)||JobLifecycle.CANCELLED.equals(s.status)||JobLifecycle.DONE.equals(s.status);
            jobPanel.setVisibility(visible?View.VISIBLE:View.GONE);
            status.setText(s.message);percentage.setText(busy?s.progress+"%":JobLifecycle.DONE.equals(s.status)?"100%":"");
            progress.setVisibility(busy?View.VISIBLE:View.GONE);progress.setIndeterminate(busy&&s.progress==0);if(s.progress>0)progress.setProgress(s.progress);
            cancel.setVisibility(busy?View.VISIBLE:View.GONE);enabled(cancel,busy&&!s.message.startsWith("Отмена"));
        }
        if(mixing){
            jobPanel.setVisibility(View.VISIBLE);status.setText(mixExport.message);percentage.setText(mixExport.progress+"%");progress.setVisibility(View.VISIBLE);progress.setIndeterminate(false);progress.setProgress(mixExport.progress);
            cancel.setText("Отменить экспорт");cancel.setVisibility(View.VISIBLE);enabled(cancel,!mixExport.cancelling);
        }else cancel.setText("Отменить обработку");
        boolean recoverable=jobs.hasRetry(),showRetry=recoverable&&!busy&&!mixing;
        retry.setVisibility(showRetry?View.VISIBLE:View.GONE);discard.setVisibility(showRetry?View.VISIBLE:View.GONE);
        if(showRetry){RecoveryPlan plan=jobs.recovery();if(plan!=null){int done=jobs.checkpoint();retry.setText(plan.batch()?"Продолжить очередь · "+done+" / "+plan.total():"Повторить разделение");}else retry.setVisibility(View.GONE);}
        enabled(pick,!busy&&!mixing&&!recoverable);enabled(batch,!busy&&!mixing&&!recoverable&&ready);enabled(start,!busy&&!mixing&&!recoverable&&audio!=null&&ready);configure.setVisibility(!ready&&!busy?View.VISIBLE:View.GONE);
        JobStore.Result latest=jobs.result();if(latest!=null&&!latest.id.equals(shownResultId))showResult(latest);
        else if(latest==null&&shownResultId!=null){shownResultId=null;result=null;resultCard.setVisibility(View.GONE);}
        if(!busy&&!mixing&&!recoverable&&latest!=null&&mixExport.updated>=s.updated&&latest.id.equals(mixExport.job)&&!mixExport.message.isEmpty()){
            jobPanel.setVisibility(View.VISIBLE);status.setText(mixExport.message);percentage.setText(mixExport.progress==100?"100%":"");progress.setVisibility(View.GONE);cancel.setVisibility(View.GONE);
        }
        enabled(save,!busy&&!mixing&&result!=null);enabled(mixer,!busy&&result!=null);
    }
    private void chooseAudio(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i,AUDIO);
    }
    private String name(Uri u){
        try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)return c.getString(0);}catch(Exception ignored){}return "audio";
    }
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(request==BATCH_AUDIO){if(code==RESULT_OK&&data!=null)receiveBatch(data);else clearBatch();return;}
        if(request==BATCH_FOLDER){if(code==RESULT_OK&&data!=null&&data.getData()!=null)launchBatch(data.getData());else clearBatch();return;}
        if(code!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();
        if(request==AUDIO){
            try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
            if(audio!=null&&!audio.equals(uri))try{getContentResolver().releasePersistableUriPermission(audio,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
            audio=uri;String title=name(uri);prefs.edit().putString("audioUri",uri.toString()).putString("audioName",title).apply();audioLabel.setText(title);syncJob();
        }else if(request==FOLDER){String error=AudioExportRequest.start(this,pendingExportId,data,null,pendingExportSelection,ExportFormat.at(pendingExportFormat));pendingExportId=null;pendingExportSelection=null;if(error!=null)Toast.makeText(this,error,Toast.LENGTH_LONG).show();syncJob();}
    }
    private void chooseBatchFormat(){
        clearBatch();
        Dialog d=new Dialog(this);d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body=column();body.setPadding(dp(20),dp(20),dp(20),dp(20));body.setBackground(UiMenus.shape(this,UiMenus.SURFACE,24,UiMenus.BORDER));
        body.addView(label("Пакетное разделение",21,fg,true));
        body.addView(label("Выберите от 2 до "+BatchPlan.MAX_FILES+" аудиофайлов. Все дорожки каждого файла будут сохранены отдельно. Используются текущие настройки модели.",14,muted,false));
        DropdownField format=new DropdownField(this);format.setItems(ExportFormat.labels());format.setSelection(AppSettings.index(prefs,"batchFormat",0,ExportFormat.values().length));body.addView(format);
        CheckBox keep=new CheckBox(this);keep.setText("Оставлять дорожки в истории приложения");keep.setTextColor(fg);UiMenus.font(keep,14,false);keep.setMinHeight(touch());keep.setChecked(false);keep.setButtonTintList(android.content.res.ColorStateList.valueOf(accent));body.addView(keep);
        body.addView(label("Дополнительные локальные WAV займут место в памяти телефона.",12,muted,false));
        Button next=button("Выбрать аудиофайлы",true);body.addView(next);next.setOnClickListener(v->{
            batchHistory=keep.isChecked();batchFormat=format.getSelectedItemPosition();prefs.edit().putInt("batchFormat",batchFormat).apply();d.dismiss();
            try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),BATCH_AUDIO);}
            catch(Exception e){Toast.makeText(this,"Выбор файлов недоступен",Toast.LENGTH_LONG).show();}
        });
        Button close=button("Отмена",false);body.addView(close);close.setOnClickListener(v->d.dismiss());d.setContentView(body);d.show();
        Window w=d.getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));w.setDimAmount(.22f);w.setLayout(Math.min(dp(440),getResources().getDisplayMetrics().widthPixels-dp(40)),-2);}
    }
    private void receiveBatch(Intent data){
        clearBatch();LinkedHashSet<Uri> uris=new LinkedHashSet<>();
        if(data.getClipData()!=null){for(int i=0;i<data.getClipData().getItemCount();i++){Uri u=data.getClipData().getItemAt(i).getUri();if(u!=null)uris.add(u);}}
        if(data.getData()!=null)uris.add(data.getData());
        if(uris.size()<2||uris.size()>BatchPlan.MAX_FILES){Toast.makeText(this,"Выберите от 2 до "+BatchPlan.MAX_FILES+" файлов",Toast.LENGTH_LONG).show();return;}
        batchInputs=new String[uris.size()];batchNames=new String[uris.size()];batchAcquired=new int[uris.size()];
        try{
            int i=0;for(Uri u:uris){batchInputs[i]=u.toString();batchAcquired[i]=BatchRequest.hold(this,u,Intent.FLAG_GRANT_READ_URI_PERMISSION);batchNames[i]=name(u);i++;}
            startActivityForResult(AudioExportRequest.folder(),BATCH_FOLDER);
        }catch(Exception e){clearBatch();Toast.makeText(this,"Очередь: "+e.getMessage(),Toast.LENGTH_LONG).show();}
    }
    private void clearBatch(){
        BatchRequest.releaseInputs(this,batchInputs,batchAcquired);
        batchInputs=null;batchNames=null;batchAcquired=null;
    }
    private void launchBatch(Uri tree){
        loadSettings();
        if(batchInputs==null||batchNames==null||!ready||jobs.state().busy()||SeparationService.activeId!=null||MixExportState.INSTANCE.snapshot().busy){clearBatch();Toast.makeText(this,"Очередь недоступна",Toast.LENGTH_LONG).show();return;}
        int treeGrant=0;String id=null;
        try{
            treeGrant=BatchRequest.hold(this,tree,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            stopService(new Intent(this,MixerService.class));MixerState.INSTANCE.pause();
            String title="Очередь · "+batchInputs.length+" файлов";
            Intent i=separationIntent(null,title).setData(tree).putExtra("batch_inputs",batchInputs).putExtra("batch_names",batchNames).putExtra("batch_acquired",batchAcquired).putExtra("batch_tree_grant",treeGrant).putExtra("batch_format",batchFormat).putExtra("batch_history",batchHistory);
            RecoveryPlan plan=RecoveryRequest.freeze(i);id=jobs.begin(plan);if(id==null)throw new IOException("Сначала завершите сохранённую задачу");
            i.putExtra("job",id);startForegroundService(i);
            batchInputs=null;batchNames=null;batchAcquired=null;
        }catch(Exception e){
            if(id==null){BatchRequest.release(this,tree,treeGrant);clearBatch();}
            else{batchInputs=null;batchNames=null;batchAcquired=null;jobs.finish(id,JobLifecycle.FAILED,"Не удалось запустить очередь: "+e.getMessage());}
            Toast.makeText(this,"Очередь: "+e.getMessage(),Toast.LENGTH_LONG).show();
        }
        syncJob();
    }
    private Intent separationIntent(String id,String title){
        return new Intent(this,SeparationService.class).setAction(SeparationService.START)
            .putExtra("job",id).putExtra("source",title).putExtra("four",four).putExtra("demucs",demucs).putExtra("splitDemucs",splitDemucs)
            .putExtra("model",selectedModel==null?"":selectedModel.id)
            .putExtra("reference",prefs.getBoolean("keepReference",true)).putExtra("xnnpack",AppSettings.xnnpack(prefs)).putExtra("backendMode",AppSettings.backend(prefs)).putExtra("quality",AppSettings.quality(prefs)).putExtra("cleanup",AppSettings.cleanup(prefs)).putExtra("threads",AppSettings.requestedThreads(prefs)).putExtra("resource",AppSettings.resource(prefs));
    }
    private void confirmHeavyMode(){
        loadSettings();
        if(!four&&!demucs&&selectedModel!=null&&ResidualCleanup.supports(selectedModel.config.stem)&&AppSettings.quality(prefs)==2&&AppSettings.cleanup(prefs)>0){
            UiMenus.confirm(this,"Режим высокого качества","Двойной анализ и очистка могут выполнять до четырёх запусков модели на фрагмент. Это существенно дольше режима «Баланс» без очистки. Качество не изменяется.","Начать",false,this::beginWithPermission,null,null);
        }else beginWithPermission();
    }
    private void beginWithPermission(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!prefs.getBoolean("askedNotifications",false)){
            prefs.edit().putBoolean("askedNotifications",true).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFICATIONS);
        }else launchJob();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);if(code==NOTIFICATIONS)launchJob();
    }
    private void launchJob(){
        loadSettings();if(audio==null||!ready||jobs.state().busy()||SeparationService.activeId!=null||MixExportState.INSTANCE.snapshot().busy)return;
        stopService(new Intent(this,MixerService.class));MixerState.INSTANCE.pause();
        String title=prefs.getString("audioName",name(audio));Intent i=separationIntent(null,title).setData(audio).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        String id=null;try{id=jobs.begin(RecoveryRequest.freeze(i));if(id==null)return;i.putExtra("job",id);startForegroundService(i);}
        catch(Exception e){if(id!=null)jobs.finish(id,JobLifecycle.FAILED,"Не удалось запустить обработку: "+e.getMessage());else Toast.makeText(this,"Не удалось сохранить задачу: "+e.getMessage(),Toast.LENGTH_LONG).show();}
        syncJob();
    }
    private void retryJob(){
        RecoveryPlan plan=jobs.recovery();if(plan==null){Toast.makeText(this,"Сохранённое задание повреждено",Toast.LENGTH_LONG).show();return;}
        String note=plan.batch()?"Готовые файлы будут пропущены. Если система прервала экспорт последнего файла, в папке может остаться неполная или повторная копия.":"Разделение будет запущено заново с сохранённой моделью и настройками. Промежуточные аудиоданные не используются.";
        UiMenus.confirm(this,"Восстановление задачи",note,"Запустить",false,()->{
            stopService(new Intent(this,MixerService.class));MixerState.INSTANCE.pause();
            int completed=jobs.checkpoint();String id=jobs.retry();if(id==null){syncJob();return;}
            try{startForegroundService(RecoveryRequest.intent(this,id,plan,completed));}catch(Exception e){jobs.finish(id,JobLifecycle.FAILED,"Не удалось восстановить задачу: "+e.getMessage());}
            syncJob();
        },null,null);
    }
    private void cancelJob(){
        JobStore.State s=jobs.state();if(!s.busy()||s.id==null)return;
        try{startService(new Intent(this,SeparationService.class).setAction(SeparationService.CANCEL).putExtra("job",s.id));status.setText("Отмена…");}catch(Exception e){status.setText("Не удалось отменить: "+e.getMessage());}
    }
    private void showResult(JobStore.Result r){
        shownResultId=r.id;result=r;exportSelection=new boolean[r.stems.length];Arrays.fill(exportSelection,true);
        trackList.removeAllViews();resultTitle.setText("Результат · "+r.stems.length+" дорожки");
        trackList.addView(label(r.source,13,muted,false));
        StringBuilder names=new StringBuilder();for(String stem:r.stems){if(names.length()>0)names.append("  ·  ");names.append(stemName(stem));}
        trackList.addView(label(names.toString(),14,fg,false));resultCard.setVisibility(View.VISIBLE);
    }
    static String stemName(String s){
        switch(s.toLowerCase(Locale.ROOT)){case "vocals":return "Вокал";case "instrumental":return "Инструментал";case "bass":return "Бас";case "drums":return "Ударные";case "other":return "Остальные инструменты";case "residual":return "Остаток";default:return s;}
    }
    private void chooseExport(){
        if(result==null||jobs.state().busy()||MixExportState.INSTANCE.snapshot().busy)return;
        Dialog d=new Dialog(this);d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout surface=column();surface.setPadding(dp(20),dp(20),dp(20),dp(20));surface.setBackground(UiMenus.shape(this,UiMenus.SURFACE,24,UiMenus.BORDER));
        surface.addView(label("Экспорт дорожек",21,fg,true));surface.addView(label("Выберите исходные разделённые дорожки",14,muted,false));
        DropdownField format=new DropdownField(this);format.setItems(ExportFormat.labels());format.setSelection(AppSettings.index(prefs,"exportFormat",0,ExportFormat.values().length));surface.addView(format);
        boolean[] chosen=exportSelection.clone();Button next=button("Выбрать папку",true);
        for(int i=0;i<result.stems.length;i++){final int index=i;CheckBox c=new CheckBox(this);c.setText(stemName(result.stems[i]));c.setTextColor(fg);c.setMinHeight(touch());UiMenus.font(c,14,false);c.setChecked(chosen[i]);c.setButtonTintList(android.content.res.ColorStateList.valueOf(accent));c.setOnCheckedChangeListener((v,checked)->{chosen[index]=checked;boolean any=false;for(boolean x:chosen)any|=x;enabled(next,any);});surface.addView(c);}
        surface.addView(next);boolean any=false;for(boolean x:chosen)any|=x;enabled(next,any);next.setOnClickListener(v->{exportSelection=chosen;pendingExportId=result.id;pendingExportSelection=chosen.clone();pendingExportFormat=format.getSelectedItemPosition();prefs.edit().putInt("exportFormat",pendingExportFormat).apply();d.dismiss();try{startActivityForResult(AudioExportRequest.folder(),FOLDER);}catch(Exception e){pendingExportId=null;pendingExportSelection=null;Toast.makeText(this,"Выбор папки недоступен",Toast.LENGTH_LONG).show();}});
        Button cancel=button("Отмена",false);surface.addView(cancel);cancel.setOnClickListener(v->d.dismiss());ScrollView scroll=new ScrollView(this);scroll.addView(surface);d.setContentView(scroll);d.show();
        Window w=d.getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));w.setDimAmount(.22f);w.setLayout(Math.min(dp(440),getResources().getDisplayMetrics().widthPixels-dp(40)),-2);}
    }
    static void copy(InputStream in,OutputStream out,AtomicBoolean stop)throws Exception{
        if(in==null||out==null)throw new IOException("Файл не открыт");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){AudioDecode.check(stop);out.write(b,0,n);}
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putStringArray("batchInputs",batchInputs);out.putStringArray("batchNames",batchNames);out.putIntArray("batchAcquired",batchAcquired);out.putInt("batchFormat",batchFormat);out.putBoolean("batchHistory",batchHistory);out.putString("pendingExportId",pendingExportId);out.putBooleanArray("pendingExportSelection",pendingExportSelection);out.putInt("pendingExportFormat",pendingExportFormat);if(result!=null){out.putString("exportId",result.id);out.putBooleanArray("exportSelection",exportSelection);}}
    @Override protected void onDestroy(){handler.removeCallbacks(tick);if(isFinishing())clearBatch();super.onDestroy();}
}

