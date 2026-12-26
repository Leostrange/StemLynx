package io.leostrange.uvr;

import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class SettingsActivity extends BaseUiActivity {
    private SharedPreferences prefs;private JobStore jobs;
    private DropdownField mode,quality,threads,cleanup,backend;private LinearLayout backendPanel;private TextView modelInfo,lockInfo,qualityInfo,cleanupInfo;private Button catalog;private LinearLayout cleanupPanel;private boolean cleanupSupported;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){refresh();handler.postDelayed(this,800);}};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);prefs=AppSettings.prefs(this);jobs=new JobStore(this);
        LinearLayout root=root();header(root,"Настройки","‹  Назад",this::finish);
        lockInfo=label("",13,accent,false);root.addView(lockInfo);lockInfo.setVisibility(View.GONE);
        LinearLayout engine=card(root);engine.addView(label("Разделение",19,fg,true));
        engine.addView(label("Режим",14,muted,false));mode=new DropdownField(this);mode.setItems(AppSettings.MODES);mode.setSelection(AppSettings.mode(prefs));engine.addView(mode);
        mode.setOnSelectionChanged(i->{prefs.edit().putInt("mode",i).apply();updateQuality();refreshModel();});
        spacer(engine,10);engine.addView(label("Качество",14,muted,false));quality=new DropdownField(this);quality.setItems(AppSettings.QUALITY);quality.setSelection(AppSettings.quality(prefs));engine.addView(quality);
        quality.setOnSelectionChanged(i->prefs.edit().putInt("quality",i).apply());
        qualityInfo=label("",12,muted,false);engine.addView(qualityInfo);updateQuality();spacer(engine,8);
        cleanupPanel=column();cleanupPanel.addView(label("Очистка остаточного вокала",14,muted,false));
        cleanup=new DropdownField(this);cleanup.setItems(AppSettings.CLEANUP);cleanup.setSelection(AppSettings.cleanup(prefs));cleanupPanel.addView(cleanup);
        cleanup.setOnSelectionChanged(i->prefs.edit().putInt("cleanup",i).apply());
        cleanupInfo=label("Повторный анализ инструментала той же моделью. 35/70% — доля коррекции, не обещанный процент удаления голоса. Медленнее; возможно ослабление инструментов.",12,muted,false);cleanupPanel.addView(cleanupInfo);engine.addView(cleanupPanel);spacer(engine,8);
        engine.addView(label("Потоки CPU",14,muted,false));threads=new DropdownField(this);threads.setItems(AppSettings.THREADS);threads.setSelection(AppSettings.threadIndex(prefs));engine.addView(threads);
        threads.setOnSelectionChanged(i->prefs.edit().putInt("threadIndex",i).apply());
        engine.addView(label("Автоматически: 1–4 потока в зависимости от доступной ОЗУ и CPU. Ручной выбор сохраняется.",12,muted,false));
        spacer(engine,10);backendPanel=column();backendPanel.addView(label("Вычислительный профиль",14,muted,false));
        backend=new DropdownField(this);backend.setItems(AppSettings.BACKENDS);backend.setSelection(AppSettings.xnnpack(prefs)?1:0);backendPanel.addView(backend);
        backend.setOnSelectionChanged(i->prefs.edit().putInt("backend",i).apply());
        backendPanel.addView(label("XNNPACK — экспериментальный CPU-профиль MDX-Net и Kuielab B. При ошибке ONNX повторяем обработку на обычном CPU; ускорение не гарантируется.",12,muted,false));engine.addView(backendPanel);
        if(Build.VERSION.SDK_INT>=31)engine.addView(label("SoC: "+Build.SOC_MANUFACTURER+" "+Build.SOC_MODEL,12,muted,false));
        spacer(root,14);LinearLayout library=card(root);library.addView(label("Модели",19,fg,true));modelInfo=label("",14,muted,false);library.addView(modelInfo);
        catalog=button("Каталог моделей  ›",true);library.addView(catalog);catalog.setOnClickListener(v->startActivity(new Intent(this,ModelCatalogActivity.class)));
        spacer(root,18);View divider=new View(this);divider.setBackgroundColor(0xff344052);root.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        Button diagnostics=button("Диагностика обработки  ›",false);root.addView(diagnostics);diagnostics.setOnClickListener(v->showDiagnostics());
        Button about=button(getString(R.string.about_title)+"  ›",false);root.addView(about);about.setOnClickListener(v->startActivity(new Intent(this,AboutActivity.class)));
        refreshModel();refresh();
    }
    @Override protected void onResume(){super.onResume();mode.setSelection(AppSettings.mode(prefs));updateQuality();refreshModel();refresh();}
    @Override protected void onStart(){super.onStart();handler.removeCallbacks(tick);handler.post(tick);}
    @Override protected void onStop(){handler.removeCallbacks(tick);super.onStop();}
    private void refresh(){
        boolean processing=jobs.state().busy()||SeparationService.activeId!=null;
        lockInfo.setVisibility(processing?View.VISIBLE:View.GONE);lockInfo.setText(processing?"Идёт разделение. Изменения моделей доступны после завершения.":"");
        backendPanel.setVisibility(AppSettings.mode(prefs)<2?View.VISIBLE:View.GONE);backend.setEnabled(!processing);
        mode.setEnabled(!processing);quality.setEnabled(!processing);threads.setEnabled(!processing);cleanup.setEnabled(!processing&&cleanupSupported);
    }
    private void refreshModel(){
        try{
            ModelStore store=new ModelStore(this,prefs);store.migrate();List<ModelStore.Entry> entries=store.list();
            int m=AppSettings.mode(prefs);ModelStore.Entry chosen=AppSettings.selected(entries,prefs.getString("selectedModel",""));
            String selected=m==3?(SplitDemucsModel.installed(this)?"HTDemucs Lite установлен":"HTDemucs Lite не установлен"):m==2?(DemucsModel.installed(this)?"HTDemucs установлен":"HTDemucs не установлен"):m==1?(AppSettings.kitReady(entries)?"Набор Kuielab B установлен":"Набор Kuielab B не установлен"):chosen==null?"Модель не выбрана":chosen.name.replaceFirst("\\.onnx$","");
            modelInfo.setText(selected+"\nУстановлено моделей: "+(entries.size()+(DemucsModel.installed(this)?1:0)+(SplitDemucsModel.installed(this)?1:0)));
            cleanupSupported=m==0&&chosen!=null&&ResidualCleanup.supports(chosen.config.stem);
            cleanupPanel.setVisibility(m==0?View.VISIBLE:View.GONE);
            cleanup.setSelection(AppSettings.cleanup(prefs));cleanup.setEnabled(cleanupSupported&&!jobs.state().busy()&&SeparationService.activeId==null);
            cleanupInfo.setText(cleanupSupported?"Повторный анализ инструментала той же моделью. 35/70% — доля коррекции, не обещанный процент удаления голоса. Медленнее; возможно ослабление инструментов.":"Доступна только для моделей вокал / инструментал.");
        }catch(Exception e){modelInfo.setText("Модели недоступны");cleanupSupported=false;cleanup.setEnabled(false);cleanupPanel.setVisibility(View.GONE);}
    }
    private void updateQuality(){
        boolean d=AppSettings.mode(prefs)>=2;quality.setItems(d?AppSettings.DEMUCS_QUALITY:AppSettings.QUALITY);quality.setSelection(AppSettings.quality(prefs));
        if(qualityInfo!=null)qualityInfo.setText(d?"HTDemucs: больше перекрытие — плавнее стыки, медленнее обработка. До 4 потоков CPU.":"Максимум использует двойной фазовый анализ и занимает больше времени.");
    }
    private void showDiagnostics(){
        String trace=RunDiagnostics.read(this);
        if(trace.isEmpty()){Toast.makeText(this,"Нет данных последней обработки",Toast.LENGTH_SHORT).show();return;}
        android.app.Dialog dialog=new android.app.Dialog(this);dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout body=column();body.setPadding(dp(18),dp(16),dp(18),dp(16));body.setBackground(UiMenus.shape(this,panel,24,UiMenus.BORDER));
        body.addView(label("Диагностика",20,fg,true));body.addView(label("Локально; без имён файлов и аудио. Можно скопировать для отчёта об ошибке.",13,muted,false));
        ScrollView scroll=new ScrollView(this);TextView text=label(trace,12,fg,false);text.setTypeface(android.graphics.Typeface.MONOSPACE);text.setTextIsSelectable(true);scroll.addView(text);body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        Button copy=button("Копировать",true);body.addView(copy);copy.setOnClickListener(v->{android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);clipboard.setPrimaryClip(ClipData.newPlainText("StemLynx diagnostics",trace));Toast.makeText(this,"Скопировано",Toast.LENGTH_SHORT).show();});
        Button close=button("Закрыть",false);body.addView(close);close.setOnClickListener(v->dialog.dismiss());dialog.setContentView(body);dialog.show();
        android.view.Window w=dialog.getWindow();if(w!=null){w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));w.setDimAmount(.22f);w.setLayout(Math.min(dp(440),getResources().getDisplayMetrics().widthPixels-dp(32)),Math.min(dp(620),(int)(getResources().getDisplayMetrics().heightPixels*.83f)));}
    }
    @Override protected void onDestroy(){if(mode!=null)mode.dismiss();if(quality!=null)quality.dismiss();if(threads!=null)threads.dismiss();if(cleanup!=null)cleanup.dismiss();if(backend!=null)backend.dismiss();handler.removeCallbacks(tick);super.onDestroy();}
}
