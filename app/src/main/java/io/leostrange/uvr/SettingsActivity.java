package io.leostrange.uvr;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class SettingsActivity extends BaseUiActivity {
    private static final int MODEL=12;
    private SharedPreferences prefs;private JobStore jobs;private ModelStore store;
    private List<ModelStore.Entry> entries=new ArrayList<>();private ModelStore.Entry selected;
    private DropdownField mode,model,quality,threads;private TextView modelInfo,kitInfo,downloadStatus,lockInfo,demucsInfo,qualityInfo;
    private Button catalog,importButton,delete,kit,cancel,demucsButton;private PopupWindow popup;
    private ProgressBar progress;private LinearLayout progressPanel;
    private boolean busy;private final AtomicBoolean stop=new AtomicBoolean();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){refresh();handler.postDelayed(this,550);}};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);prefs=AppSettings.prefs(this);jobs=new JobStore(this);
        LinearLayout root=root();header(root,"Настройки","‹  Назад",()->onBackPressed());
        lockInfo=label("",13,accent,false);root.addView(lockInfo);lockInfo.setVisibility(View.GONE);
        LinearLayout engine=card(root);engine.addView(label("Разделение",19,fg,true));
        engine.addView(label("Режим",14,muted,false));mode=new DropdownField(this);mode.setItems(AppSettings.MODES);mode.setSelection(AppSettings.mode(prefs));engine.addView(mode);
        mode.setOnSelectionChanged(i->{prefs.edit().putInt("mode",i).apply();updateQuality();refresh();});
        spacer(engine,10);engine.addView(label("Качество",14,muted,false));quality=new DropdownField(this);quality.setItems(AppSettings.QUALITY);quality.setSelection(AppSettings.quality(prefs));engine.addView(quality);
        quality.setOnSelectionChanged(i->prefs.edit().putInt("quality",i).apply());
        qualityInfo=label("",12,muted,false);engine.addView(qualityInfo);updateQuality();spacer(engine,8);
        engine.addView(label("Потоки CPU",14,muted,false));threads=new DropdownField(this);threads.setItems(AppSettings.THREADS);threads.setSelection(AppSettings.threadIndex(prefs));engine.addView(threads);
        threads.setOnSelectionChanged(i->prefs.edit().putInt("threadIndex",i).apply());
        spacer(root,14);
        LinearLayout library=card(root);library.addView(label("Модели",19,fg,true));
        modelInfo=label("Нет установленных моделей",13,muted,false);library.addView(modelInfo);
        model=new DropdownField(this);library.addView(model);model.setOnSelectionChanged(i->{if(i>=0&&i<entries.size()){select(entries.get(i));refresh();}});
        catalog=button("Каталог моделей",true);library.addView(catalog);catalog.setOnClickListener(v->showCatalog());
        importButton=button("Импортировать ONNX",false);library.addView(importButton);importButton.setOnClickListener(v->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),MODEL));
        delete=button("Удалить выбранную модель",false);library.addView(delete);delete.setOnClickListener(v->confirmDelete());
        spacer(library,8);kitInfo=label("",13,muted,false);library.addView(kitInfo);
        kit=button("Скачать набор 4 дорожки",false);library.addView(kit);kit.setOnClickListener(v->confirmKit());
        spacer(library,8);demucsInfo=label("",13,muted,false);library.addView(demucsInfo);
        demucsButton=button("Скачать HTDemucs",false);library.addView(demucsButton);demucsButton.setOnClickListener(v->manageDemucs());
        progressPanel=column();spacer(progressPanel,12);downloadStatus=label("",13,muted,false);progressPanel.addView(downloadStatus);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progressPanel.addView(progress,new LinearLayout.LayoutParams(-1,dp(12)));
        cancel=button("Отменить загрузку",false);progressPanel.addView(cancel);cancel.setOnClickListener(v->{stop.set(true);downloadStatus.setText("Отмена…");});
        library.addView(progressPanel);progressPanel.setVisibility(View.GONE);
        spacer(root,18);View divider=new View(this);divider.setBackgroundColor(0xff344052);root.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        Button diagnostics=button("Диагностика обработки  ›",false);root.addView(diagnostics);diagnostics.setOnClickListener(v->showDiagnostics());
        Button about=button(getString(R.string.about_title)+"  ›",false);root.addView(about);about.setOnClickListener(v->startActivity(new Intent(this,AboutActivity.class)));
        try{store=new ModelStore(this,prefs);store.migrate();reloadModels();}catch(Exception e){modelInfo.setText("Ошибка каталога: "+e.getMessage());}
        refresh();
    }
    @Override protected void onStart(){super.onStart();handler.removeCallbacks(tick);handler.post(tick);}
    @Override protected void onStop(){handler.removeCallbacks(tick);super.onStop();}
    private boolean processing(){return jobs.state().busy()||SeparationService.activeId!=null;}
    private void refresh(){
        boolean processing=processing(), editable=!busy&&!processing;
        lockInfo.setVisibility(processing?View.VISIBLE:View.GONE);lockInfo.setText(processing?"Идёт разделение. Изменения моделей доступны после завершения.":"");
        mode.setEnabled(editable);quality.setEnabled(editable);threads.setEnabled(editable);model.setEnabled(editable&&!entries.isEmpty()&&mode.getSelectedItemPosition()==0);
        enabled(catalog,editable&&store!=null);enabled(importButton,editable&&store!=null);enabled(delete,editable&&selected!=null);
        boolean ready=AppSettings.kitReady(entries);kitInfo.setText(ready?"Набор Kuielab B установлен":"Набор Kuielab B: вокал, бас и ударные · 81,4 МБ");
        kit.setVisibility(ready?View.GONE:View.VISIBLE);enabled(kit,editable&&store!=null);
        boolean demucsReady=DemucsModel.installed(this);demucsInfo.setText(demucsReady?"HTDemucs установлен · экспериментальный":"HTDemucs · 165,6 МБ · требуется много ОЗУ");demucsButton.setText(demucsReady?"Удалить HTDemucs":"Скачать HTDemucs");enabled(demucsButton,editable);
        cancel.setVisibility(busy?View.VISIBLE:View.GONE);progress.setVisibility(busy?View.VISIBLE:View.GONE);
        if(!editable&&popup!=null)popup.dismiss();
    }
    private void updateQuality(){
        boolean d=AppSettings.mode(prefs)==2;
        quality.setItems(d?AppSettings.DEMUCS_QUALITY:AppSettings.QUALITY);
        quality.setSelection(AppSettings.quality(prefs));
        if(qualityInfo!=null)qualityInfo.setText(d?"HTDemucs: больше перекрытие — плавнее стыки, медленнее обработка. До 4 потоков CPU.":"Максимум использует двойной фазовый анализ и занимает больше времени.");
    }
    private void manageDemucs(){
        if(busy||processing())return;
        if(DemucsModel.installed(this)){
            UiMenus.confirm(this,"Удалить HTDemucs?","Другие модели останутся установленными.","Удалить",true,()->{if(!processing()){boolean ok=DemucsModel.file(this).delete();setBusy(false,ok?"HTDemucs удалён":"Не удалось удалить HTDemucs");}},null,null);
        }else UiMenus.confirm(this,"HTDemucs (эксперимент)","165,6 МБ. Для обработки требуется не менее 4 ГиБ доступной ОЗУ; возможны ограничения Android. Сейчас "+RunDiagnostics.memoryText(this)+". Модель разделяет ударные, бас, прочие инструменты и вокал.","Скачать",false,()->{
            if(busy||processing())return;stop.set(false);setBusy(true,"Загрузка HTDemucs…");
            worker.execute(()->{try{DemucsModel.download(this,stop,this::reportProgress);finished("HTDemucs установлен");}catch(Exception e){finished(stop.get()?"Отменено":"HTDemucs: "+e.getMessage());}});
        },"Источник",()->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://huggingface.co/StemSplitio/htdemucs-onnx"))));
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
    private void select(ModelStore.Entry entry){selected=entry;prefs.edit().putString("selectedModel",entry.id).apply();modelInfo.setText(entry.config.stem+" · "+entry.config.fft+" FFT · "+entry.config.frames+" frames");}
    private void reloadModels(){
        if(store==null)return;entries=store.list();String id=prefs.getString("selectedModel","");
        ArrayList<String> names=new ArrayList<>();int chosen=0;for(int i=0;i<entries.size();i++){ModelStore.Entry e=entries.get(i);names.add(e.name);if(e.id.equals(id))chosen=i;}
        if(entries.isEmpty()){names.add("Нет установленных моделей");selected=null;modelInfo.setText("Импортируйте или скачайте MDX-Net");}
        model.setItems(names);model.setSelection(chosen);if(!entries.isEmpty())select(entries.get(chosen));refresh();
    }
    private void showCatalog(){
        if(busy||processing())return;if(popup!=null&&popup.isShowing()){popup.dismiss();return;}
        List<UiMenus.Option> options=new ArrayList<>();
        for(ModelCatalog.Item item:ModelCatalog.ITEMS){
            boolean installed=false;for(ModelStore.Entry e:entries)if(e.id.equals(item.modelHash)){installed=true;break;}
            options.add(new UiMenus.Option(item.name,item.description,String.format(Locale.ROOT,"%.1f МБ",item.size/1e6),installed));
        }
        popup=UiMenus.show(catalog,options,-1,which->{
            ModelCatalog.Item item=ModelCatalog.ITEMS[which];UiMenus.confirm(this,item.name,"Скачать модель из хранилища UVR? Размер "+String.format(Locale.ROOT,"%.1f МБ",item.size/1e6)+". Модели распространяются по собственным лицензиям.","Скачать",false,()->download(item),"Источник модели",()->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/TRvlvr/model_repo/releases/tag/all_public_uvr_models"))));
        },()->popup=null);
    }
    private void setBusy(boolean yes,String message){
        busy=yes;progressPanel.setVisibility(View.VISIBLE);downloadStatus.setText(message);
        if(yes){progress.setProgress(0);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        refresh();
    }
    private void reportProgress(int p,String m){runOnUiThread(()->{if(!isDestroyed()){progress.setProgress(p);downloadStatus.setText(m);}});}
    private void finished(String m){runOnUiThread(()->{if(!isDestroyed()){reloadModels();setBusy(false,m);}});}
    private void download(ModelCatalog.Item item){
        if(busy||processing())return;stop.set(false);setBusy(true,"Загрузка модели…");
        worker.execute(()->{
            File temp=new File(getCacheDir(),"download.part");
            try{ModelCatalog.download(item,temp,stop,this::reportProgress);AudioDecode.check(stop);store.install(temp,item.file);finished("Модель установлена");}
            catch(Exception e){finished(stop.get()?"Отменено":"Загрузка: "+e.getMessage());}finally{temp.delete();}
        });
    }
    private void confirmKit(){
        UiMenus.confirm(this,"Набор Kuielab B","Три MDX-Net модели: вокал, бас и ударные. До 81,4 МБ. Установленные модели не скачиваются повторно.","Скачать",false,this::downloadKit,null,null);
    }
    private void downloadKit(){
        if(busy||processing())return;ModelStore.Entry[] installed=AppSettings.kit(entries);
        stop.set(false);setBusy(true,"Загрузка набора…");
        worker.execute(()->{
            File temp=new File(getCacheDir(),"kit.part");
            try{
                for(int i=0;i<3;i++){if(installed[i]!=null)continue;int index=i;ModelCatalog.Item item=ModelCatalog.ITEMS[AppSettings.KIT_ITEMS[i]];
                    ModelCatalog.download(item,temp,stop,(v,t)->reportProgress((index*100+v)/3,t));AudioDecode.check(stop);
                    if(!ModelConfig.hash(temp).equals(AppSettings.KIT_IDS[i]))throw new IOException("Хэш модели не соответствует набору");store.install(temp,item.file);temp.delete();
                }finished("Набор установлен");
            }catch(Exception e){finished(stop.get()?"Отменено":"Набор: "+e.getMessage());}finally{temp.delete();}
        });
    }
    private void confirmDelete(){
        ModelStore.Entry entry=selected;if(entry==null||busy||processing())return;
        UiMenus.confirm(this,"Удалить модель?",entry.name+" будет удалена только из приложения.","Удалить",true,()->{
            if(processing())return;
            if(store.delete(entry)){reloadModels();setBusy(false,"Модель удалена");}else setBusy(false,"Не удалось удалить модель");
        },null,null);
    }
    private String name(Uri u){try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)return c.getString(0);}catch(Exception ignored){}return "model.onnx";}
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);if(request!=MODEL||code!=RESULT_OK||data==null||data.getData()==null||busy||processing())return;
        Uri uri=data.getData();String name=name(uri);stop.set(false);setBusy(true,"Импорт модели…");
        worker.execute(()->{
            File temp=new File(getCacheDir(),"import.tmp");
            try{
                if(!name.toLowerCase(Locale.ROOT).endsWith(".onnx"))throw new IOException("Выберите .onnx");
                try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(temp)){MainActivity.copy(in,out,stop);}
                AudioDecode.check(stop);store.install(temp,name);finished("Модель установлена");
            }catch(Exception e){finished(stop.get()?"Отменено":"Импорт: "+e.getMessage());}finally{temp.delete();}
        });
    }
    @Override public void onBackPressed(){
        if(busy){UiMenus.confirm(this,"Отменить загрузку?","Загрузка или импорт модели ещё выполняются.","Отменить",true,()->{stop.set(true);downloadStatus.setText("Отмена…");},null,null);}
        else finish();
    }
    @Override protected void onDestroy(){if(popup!=null)popup.dismiss();if(model!=null)model.dismiss();if(mode!=null)mode.dismiss();if(quality!=null)quality.dismiss();if(threads!=null)threads.dismiss();handler.removeCallbacks(tick);stop.set(true);worker.shutdownNow();super.onDestroy();}
}
