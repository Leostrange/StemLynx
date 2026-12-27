package io.leostrange.uvr;

import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class SettingsActivity extends BaseUiActivity {
    private SharedPreferences prefs;private JobStore jobs;
    private DropdownField mode,quality,threads,cleanup,backend,resource;private LinearLayout backendPanel;private TextView modelInfo,lockInfo,qualityInfo,cleanupInfo,backendInfo,threadInfo;private Button catalog;private TextView batteryInfo;private LinearLayout cleanupPanel;private boolean cleanupSupported,builtInTwoStem;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){refresh();handler.postDelayed(this,800);}};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);prefs=AppSettings.prefs(this);jobs=new JobStore(this);
        LinearLayout root=root();header(root,"Настройки","‹  Назад",this::finish);
        lockInfo=label("",13,accent,false);root.addView(lockInfo);lockInfo.setVisibility(View.GONE);
        Button custom=button("Кастомизация  ›",false);root.addView(custom);custom.setOnClickListener(v->startActivity(new Intent(this,CustomizationActivity.class)));spacer(root,12);
        LinearLayout engine=card(root);engine.addView(label("Разделение",18,fg,true));
        engine.addView(label("Режим",14,muted,false));mode=new DropdownField(this);mode.setItems(AppSettings.MODES);mode.setSelection(AppSettings.mode(prefs));engine.addView(mode);
        mode.setOnSelectionChanged(i->{prefs.edit().putInt("mode",i).apply();updateQuality();updateCompute();refreshModel();refresh();});
        spacer(engine,10);engine.addView(label("Качество",14,muted,false));quality=new DropdownField(this);quality.setItems(AppSettings.QUALITY);quality.setSelection(AppSettings.quality(prefs));engine.addView(quality);
        quality.setOnSelectionChanged(i->prefs.edit().putInt("quality",i).apply());
        qualityInfo=label("",12,muted,false);engine.addView(qualityInfo);updateQuality();spacer(engine,8);
        cleanupPanel=column();cleanupPanel.addView(label("Очистка остаточного вокала",14,muted,false));
        cleanup=new DropdownField(this);cleanup.setItems(AppSettings.CLEANUP);cleanup.setSelection(AppSettings.cleanup(prefs));cleanupPanel.addView(cleanup);
        cleanup.setOnSelectionChanged(i->prefs.edit().putInt("cleanup",i).apply());
        cleanupInfo=label("Повторный анализ инструментала той же моделью. 35/70% — доля коррекции. Адаптивная плавно меняет коррекцию и защищает пики по энергии и согласованности сигнала. Медленнее; возможно ослабление инструментов.",12,muted,false);cleanupPanel.addView(cleanupInfo);engine.addView(cleanupPanel);
        spacer(root,12);LinearLayout performance=card(root);performance.addView(label("Производительность",18,fg,true));
        performance.addView(label("Потоки CPU",14,muted,false));threads=new DropdownField(this);threads.setItems(AppSettings.THREADS);threads.setSelection(AppSettings.threadIndex(prefs));performance.addView(threads);
        threads.setOnSelectionChanged(i->{prefs.edit().putInt("threadIndex",CpuProfile.savedThreadIndex(i,AppSettings.mode(prefs)>=2)).apply();updateComputeInfo();});
        threadInfo=label("",12,muted,false);performance.addView(threadInfo);
        spacer(performance,8);performance.addView(label("Профиль ресурсов",14,muted,false));resource=new DropdownField(this);resource.setItems(CpuProfile.RESOURCES);resource.setSelection(AppSettings.resource(prefs));performance.addView(resource);
        resource.setOnSelectionChanged(i->{prefs.edit().putInt("resourceProfile",i).apply();updateComputeInfo();refresh();});
        performance.addView(label("Экономный ограничивает вычисления одним потоком, не меняя модель и качество. Возможна более медленная обработка.",12,muted,false));
        spacer(performance,10);backendPanel=column();backendPanel.addView(label("Вычислительный профиль",14,muted,false));
        backend=new DropdownField(this);backend.setItems(AppSettings.BACKENDS);backend.setSelection(AppSettings.backend(prefs));backendPanel.addView(backend);
        backend.setOnSelectionChanged(i->{prefs.edit().putInt("backend",i).apply();updateComputeInfo();});
        backendInfo=label("",12,muted,false);backendPanel.addView(backendInfo);performance.addView(backendPanel);updateCompute();
        if(Build.VERSION.SDK_INT>=31)performance.addView(label("SoC: "+Build.SOC_MANUFACTURER+" "+Build.SOC_MODEL,12,muted,false));
        spacer(root,12);LinearLayout background=card(root);background.addView(label("Фоновая обработка",18,fg,true));
        batteryInfo=label("",14,muted,false);background.addView(batteryInfo);
        background.addView(label("Если система надолго приостанавливает расчёт, проверьте настройки батареи для StemLynx. Разрешение задаётся только вами; оно не гарантирует отсутствие пауз в HyperOS.",12,muted,false));
        Button batterySettings=button("Оптимизация батареи  ›",false);background.addView(batterySettings);
        batterySettings.setOnClickListener(v->openPowerSettings(false));
        Button appSettings=button("Настройки приложения Android  ›",false);background.addView(appSettings);
        appSettings.setOnClickListener(v->openPowerSettings(true));
        Switch keepScreen=new Switch(this);keepScreen.setText("Не гасить экран во время разделения");keepScreen.setTextColor(fg);UiMenus.font(keepScreen,14,false);keepScreen.setMinHeight(touch());keepScreen.setThumbTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{accent,muted}));
        keepScreen.setChecked(prefs.getBoolean("keepProcessingScreen",false));keepScreen.setOnCheckedChangeListener((v,checked)->prefs.edit().putBoolean("keepProcessingScreen",checked).apply());background.addView(keepScreen);
        background.addView(label("Действует только на открытом главном экране и только во время разделения. При выходе из приложения или остановке задачи отключается. Расход батареи увеличится.",12,muted,false));
        spacer(root,12);LinearLayout playback=card(root);playback.addView(label("Микшер",18,fg,true));
        Switch reference=new Switch(this);reference.setText("Сохранять оригинал для сравнения A/B");reference.setTextColor(fg);UiMenus.font(reference,14,false);reference.setMinHeight(touch());reference.setThumbTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{accent,muted}));reference.setChecked(prefs.getBoolean("keepReference",true));reference.setOnCheckedChangeListener((v,checked)->prefs.edit().putBoolean("keepReference",checked).apply());playback.addView(reference);
        playback.addView(label("Дополнительная стереодорожка WAV. При нехватке места сравнение будет недоступно.",12,muted,false));
        spacer(root,14);LinearLayout library=card(root);library.addView(label("Модели",19,fg,true));modelInfo=label("",14,muted,false);library.addView(modelInfo);
        catalog=button("Каталог моделей  ›",true);library.addView(catalog);catalog.setOnClickListener(v->startActivity(new Intent(this,ModelCatalogActivity.class)));
        spacer(root,18);View divider=new View(this);divider.setBackgroundColor(appearance.border);root.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        Button diagnostics=button("Диагностика обработки  ›",false);root.addView(diagnostics);diagnostics.setOnClickListener(v->startActivity(new Intent(this,DiagnosticsActivity.class)));
        Button about=button(getString(R.string.about_title)+"  ›",false);root.addView(about);about.setOnClickListener(v->startActivity(new Intent(this,AboutActivity.class)));
        refreshModel();refresh();
    }
    @Override protected void onResume(){super.onResume();mode.setSelection(AppSettings.mode(prefs));updateQuality();updateCompute();refreshModel();refresh();}
    @Override protected void onStart(){super.onStart();handler.removeCallbacks(tick);handler.post(tick);}
    @Override protected void onStop(){handler.removeCallbacks(tick);super.onStop();}
    private void openPowerSettings(boolean details){
        Intent intent=details?new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())):new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
        try{startActivity(intent);}catch(ActivityNotFoundException|SecurityException e){
            if(!details){openPowerSettings(true);return;}
            Toast.makeText(this,"Откройте настройки приложения в настройках Android.",Toast.LENGTH_LONG).show();
        }
    }
    private void refreshPowerInfo(){
        if(batteryInfo==null)return;
        PowerManager p=getSystemService(PowerManager.class);
        android.app.ActivityManager am=getSystemService(android.app.ActivityManager.class);
        boolean exempt=p!=null&&p.isIgnoringBatteryOptimizations(getPackageName());
        boolean restricted=Build.VERSION.SDK_INT>=28&&am!=null&&am.isBackgroundRestricted();
        batteryInfo.setText("Оптимизация батареи: "+(exempt?"исключение предоставлено":"исключение не предоставлено")+"\nФоновое ограничение Android: "+(Build.VERSION.SDK_INT<28?"не определяется":restricted?"есть":"не обнаружено"));
    }
    private void refresh(){
        refreshPowerInfo();
        boolean processing=jobs.state().busy()||SeparationService.activeId!=null;
        lockInfo.setVisibility(processing?View.VISIBLE:View.GONE);lockInfo.setText(processing?"Идёт разделение. Изменения моделей доступны после завершения.":"");
        backend.setEnabled(!processing&&AppSettings.mode(prefs)<2);updateComputeInfo();
        mode.setEnabled(!processing);quality.setEnabled(!processing);threads.setEnabled(!processing&&AppSettings.resource(prefs)==0);resource.setEnabled(!processing);cleanup.setEnabled(!processing&&cleanupSupported);
    }
    private void updateCompute(){
        boolean demucs=AppSettings.mode(prefs)>=2;
        threads.setItems(demucs?CpuProfile.DEMUCS_THREADS:AppSettings.THREADS);
        threads.setSelection(CpuProfile.displayedThreadIndex(AppSettings.threadIndex(prefs),demucs));
        backend.setItems(demucs?new String[]{AppSettings.BACKENDS[0]}:AppSettings.BACKENDS);
        backend.setSelection(demucs?0:AppSettings.backend(prefs));
        
        updateComputeInfo();
    }
    private void updateComputeInfo(){
        boolean demucs=AppSettings.mode(prefs)>=2;
        android.app.ActivityManager.MemoryInfo memory=RunDiagnostics.memory(this);
        int thermal=ComputeStore.thermal(this);boolean powerSave=ComputeStore.powerSave(this);
        int effective=AppSettings.mode(prefs)==0&&builtInTwoStem
            ?CpuProfile.chooseMdxDevice(AppSettings.requestedThreads(prefs),Runtime.getRuntime().availableProcessors(),memory.availMem,memory.lowMemory,AppSettings.resource(prefs),thermal,powerSave)
            :CpuProfile.chooseDevice(AppSettings.requestedThreads(prefs),Runtime.getRuntime().availableProcessors(),memory.availMem,demucs,AppSettings.mode(prefs)==3,memory.lowMemory,AppSettings.resource(prefs),thermal,powerSave);
        if(backendInfo!=null){
            int b=AppSettings.backend(prefs);
            backendInfo.setText(demucs?"HTDemucs и HTDemucs Lite используют CPU. XNNPACK доступен только для MDX-Net и Kuielab B.":b==2?"Авто: сначала CPU, затем безопасные пробные запуски XNNPACK при ≥3 ГиБ свободной ОЗУ. Учитывает скорость, температуру и сбои. Для сравнения нужны 2 успешных запуска каждого профиля от 20 секунд.":b==1?"XNNPACK — экспериментальный CPU-профиль. При ошибке ONNX повторяем на обычном CPU; ускорение не гарантируется.":"Стабильный CPU. Авто использует результаты успешных замеров.");
        }
        threadInfo.setText("Оценка: "+effective+" поток(а) · "+(demucs?"HTDemucs: не более 4 потоков.":"Авто: 1–4 потока с учётом ОЗУ, нагрева и энергосбережения. Для штатных двухдорожечных MDX — проба 4 потоков от 2,25 ГиБ доступной ОЗУ перед расчётом.")+(thermal>=2?" · Нагрев ограничивает авто.":""));
    }
    private void refreshModel(){
        try{
            ModelStore store=new ModelStore(this,prefs);store.migrate();List<ModelStore.Entry> entries=store.list();
            int m=AppSettings.mode(prefs);ModelStore.Entry chosen=AppSettings.selected(entries,prefs.getString("selectedModel",""));
            String selected=m==3?(SplitDemucsModel.installed(this)?"HTDemucs Lite установлен":"HTDemucs Lite не установлен"):m==2?(DemucsModel.installed(this)?"HTDemucs установлен":"HTDemucs не установлен"):m==1?(AppSettings.kitReady(entries)?"Набор Kuielab B установлен":"Набор Kuielab B не установлен"):chosen==null?"Модель не выбрана":chosen.name.replaceFirst("\\.onnx$","");
            modelInfo.setText(selected+"\nУстановлено моделей: "+(entries.size()+(DemucsModel.installed(this)?1:0)+(SplitDemucsModel.installed(this)?1:0)));
            builtInTwoStem=m==0&&chosen!=null&&!chosen.custom();
            cleanupSupported=m==0&&chosen!=null&&ResidualCleanup.supports(chosen.config.stem);
            cleanupPanel.setVisibility(View.VISIBLE);
            cleanup.setItems(cleanupSupported?AppSettings.CLEANUP:new String[]{"Недоступна в текущем режиме"});
            cleanup.setSelection(cleanupSupported?AppSettings.cleanup(prefs):0);cleanup.setEnabled(cleanupSupported&&!jobs.state().busy()&&SeparationService.activeId==null);
            cleanupInfo.setText(cleanupSupported?"Повторный анализ инструментала той же моделью. 35/70% — доля коррекции. Адаптивная плавно меняет коррекцию и защищает пики по энергии и согласованности сигнала. Медленнее; возможно ослабление инструментов.":m!=0?"Для четырёх дорожек недоступна. Выберите режим «2 дорожки» и модель вокала или инструментала.":chosen==null?"Сначала установите и выберите модель вокала или инструментала.":"Доступна только для моделей вокал / инструментал.");
        }catch(Exception e){modelInfo.setText("Модели недоступны");builtInTwoStem=false;cleanupSupported=false;cleanup.setEnabled(false);cleanupPanel.setVisibility(View.VISIBLE);cleanup.setItems(new String[]{"Недоступна"});cleanupInfo.setText("Не удалось прочитать каталог моделей.");}
    }
    private void updateQuality(){
        boolean d=AppSettings.mode(prefs)>=2;quality.setItems(d?AppSettings.DEMUCS_QUALITY:AppSettings.QUALITY);quality.setSelection(AppSettings.quality(prefs));
        if(qualityInfo!=null)qualityInfo.setText(d?"HTDemucs: больше перекрытие — плавнее стыки, медленнее обработка. До 4 потоков CPU.":"Максимум использует двойной фазовый анализ и занимает больше времени.");
    }
    @Override protected void onDestroy(){if(mode!=null)mode.dismiss();if(quality!=null)quality.dismiss();if(threads!=null)threads.dismiss();if(cleanup!=null)cleanup.dismiss();if(backend!=null)backend.dismiss();if(resource!=null)resource.dismiss();handler.removeCallbacks(tick);super.onDestroy();}
}

