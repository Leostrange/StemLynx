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

/** Single full-screen model library: install, select, import and remove. */
public final class ModelCatalogActivity extends BaseUiActivity {
    private static final int IMPORT=12;
    
    private SharedPreferences prefs;private JobStore jobs;private ModelStore store;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean stop=new AtomicBoolean();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ArrayList<Button> controls=new ArrayList<>();
    private LinearLayout list,taskPanel,operationCard,importCard;private TextView memory,status,taskStatus,demucsMemory,splitMemory;private ProgressBar taskProgress;
    private Button abort,demucsSelect,splitSelect,clearOld,clearParts;private boolean busy;
    private LinearLayout customForm;private File pendingCustom;
    private List<ModelStore.Entry> entries=new ArrayList<>();
    private EditText search;private DropdownField filter;private TextView emptyMatches;
    private static final class ModelRow {final View view,heading;final String name;final int category;final boolean installed;
        ModelRow(View view,View heading,String name,int category,boolean installed){this.view=view;this.heading=heading;this.name=name;this.category=category;this.installed=installed;}}
    private final List<ModelRow> modelRows=new ArrayList<>();private final List<View> headings=new ArrayList<>();private View currentHeading;private int category;
    private void applyFilter(){
        if(search==null||filter==null)return;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);int f=filter.getSelectedItemPosition();int count=0;
        for(View h:headings)h.setVisibility(View.GONE);
        for(ModelRow r:modelRows){boolean visible=(q.isEmpty()||r.name.contains(q))&&(f==0||(f==1&&r.installed)||(f==2&&r.category!=1)||(f==3&&r.category==1));r.view.setVisibility(visible?View.VISIBLE:View.GONE);if(visible){count++;r.heading.setVisibility(View.VISIBLE);}}
        if(emptyMatches!=null)emptyMatches.setVisibility(count==0?View.VISIBLE:View.GONE);
    }
    private final Runnable tick=new Runnable(){public void run(){refreshLocks();handler.postDelayed(this,1200);}};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);prefs=AppSettings.prefs(this);jobs=new JobStore(this);
        LinearLayout root=root();header(root,"Каталог моделей","‹ Назад",this::onBackPressed);
        LinearLayout overview=card(root);overview.addView(label("Хранилище моделей",19,fg,true));memory=label("",14,muted,false);overview.addView(memory);status=label("",13,accent,false);overview.addView(status);
        overview.addView(label("Все модели работают локально после скачивания. Размер файла не равен объёму ОЗУ. Пик в тесте — ориентир на настольном CPU, а не минимальные требования Android.",13,muted,false));
        spacer(root,10);search=new EditText(this);search.setSingleLine(true);search.setHint("Поиск по названию модели");editField(search);root.addView(search);
        filter=new DropdownField(this);filter.setItems(new String[]{"Все модели","Установленные","2 дорожки","4 дорожки"});gapBefore(root,filter);filter.setOnSelectionChanged(i->applyFilter());
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){} public void onTextChanged(CharSequence s,int start,int before,int count){applyFilter();}public void afterTextChanged(android.text.Editable e){}});
        spacer(root,10);
        taskPanel=card(root);taskStatus=label("",14,fg,true);taskPanel.addView(taskStatus);taskProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);taskProgress.setMax(100);taskPanel.addView(taskProgress,new LinearLayout.LayoutParams(-1,dp(12)));abort=button("Отменить",false);taskPanel.addView(abort);abort.setOnClickListener(v->{if(customForm!=null){cancelCustom();return;}stop.set(true);taskStatus.setText("Отмена…");});taskPanel.setVisibility(View.GONE);
        list=column();root.addView(list,new LinearLayout.LayoutParams(-1,-2));
        try{store=new ModelStore(this,prefs);store.migrate();render();}catch(Exception e){status.setText("Хранилище недоступно: "+message(e));}
    }
    @Override protected void onStart(){super.onStart();handler.removeCallbacks(tick);handler.post(tick);}
    @Override protected void onStop(){handler.removeCallbacks(tick);super.onStop();}
    private boolean processing(){return jobs.state().busy()||SeparationService.activeId!=null;}
    private boolean editable(){return !busy&&!processing()&&store!=null;}
    private boolean enoughRam(){android.app.ActivityManager.MemoryInfo m=RunDiagnostics.memory(this);return ModelRequirements.demucsAvailable(m.availMem,m.lowMemory);}
    private boolean enoughSplitRam(){android.app.ActivityManager.MemoryInfo m=RunDiagnostics.memory(this);return ModelRequirements.splitDemucsAvailable(m.availMem,m.lowMemory);}
    private String size(long bytes){return String.format(Locale.ROOT,"%.1f МБ",bytes/1e6);}
    private ModelStore.Entry entry(String id){for(ModelStore.Entry e:entries)if(e.id.equals(id))return e;return null;}
    private void refreshLocks(){
        boolean processing=processing(),edit=editable();
        memory.setText("ОЗУ: "+RunDiagnostics.memoryText(this)+"\nСвободное место: "+String.format(Locale.ROOT,"%.1f ГиБ",getFilesDir().getUsableSpace()/1073741824d));
        long installedBytes=0;for(ModelStore.Entry e:entries)installedBytes+=e.file.length();
        if(DemucsModel.file(this).isFile())installedBytes+=DemucsModel.file(this).length();
        for(int i=0;i<SplitDemucsModel.PARTS;i++){File f=SplitDemucsModel.part(SplitDemucsModel.folder(this),i);if(f.isFile())installedBytes+=f.length();}
        long partial=ModelDownloadStore.partialBytes(this),obsolete=ModelDownloadStore.obsoleteBytes(this);
        memory.append("\nМодели: "+size(installedBytes)+" · Недокачано: "+size(partial)+"\nУстаревшие временные файлы: "+size(obsolete));
        if(processing)status.setText("Разделение выполняется — изменения временно недоступны.");
        else if(!busy)status.setText("Установлено моделей: "+(entries.size()+(DemucsModel.installed(this)?1:0)+(SplitDemucsModel.installed(this)?1:0)));
        for(Button b:controls)enabled(b,edit);if(search!=null)search.setEnabled(!busy);if(filter!=null)filter.setEnabled(!busy);
        if(clearOld!=null)enabled(clearOld,edit&&obsolete>0);if(clearParts!=null)enabled(clearParts,edit&&partial>0);
        if(demucsMemory!=null){boolean ok=enoughRam();demucsMemory.setText(ok?"Проверка ОЗУ пройдена. Работа всё ещё экспериментальная.":"Недостаточно доступной ОЗУ для HTDemucs. Используйте HTDemucs Lite или Kuielab B.");demucsMemory.setTextColor(ok?accent:appearance.warning());if(demucsSelect!=null){enabled(demucsSelect,edit&&ok);demucsSelect.setText(ok?"Выбрать HTDemucs":"Требуется больше ОЗУ");}}
        if(splitMemory!=null){boolean ok=enoughSplitRam();splitMemory.setText(ok?"Проверка ОЗУ пройдена. Android ещё требует тестирования.":"Недостаточно доступной ОЗУ для HTDemucs Lite.");splitMemory.setTextColor(ok?accent:appearance.warning());if(splitSelect!=null){enabled(splitSelect,edit&&ok);splitSelect.setText(ok?"Выбрать HTDemucs Lite":"Требуется больше ОЗУ");}}
    }
    private void section(String text){category++;TextView h=label(text,18,fg,true);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);lp.bottomMargin=dp(4);list.addView(h,lp);currentHeading=h;headings.add(h);}
    private LinearLayout item(String name,String description,String details,String requirements,String state,boolean selected){
        LinearLayout c=card(list);LinearLayout.LayoutParams cp=(LinearLayout.LayoutParams)c.getLayoutParams();cp.bottomMargin=dp(10);c.setLayoutParams(cp);
        if(selected)c.setBackground(UiMenus.shape(this,panel,16,accent));
        c.addView(label(name,17,fg,true));c.addView(label(details,12,muted,false));spacer(c,3);c.addView(label(description,14,fg,false));c.addView(label(requirements,12,muted,false));
        TextView tag=label((selected?"✓ ":"")+state,12,selected?accent:muted,true);c.addView(tag);
        modelRows.add(new ModelRow(c,currentHeading,(name+" "+description).toLowerCase(Locale.ROOT),category,selected||state.equals("Установлен")||state.equals("Установлена")));return c;
    }
    private Button action(LinearLayout c,String label,boolean primary,Runnable onClick){
        Button b=button(label,primary);c.addView(b);b.setOnClickListener(v->{if(editable()){operationCard=c;onClick.run();}});controls.add(b);return b;
    }
    private void render(){
        if(store==null)return;entries=store.list();list.removeAllViews();modelRows.clear();headings.clear();category=0;operationCard=null;controls.clear();clearOld=null;clearParts=null;demucsMemory=null;demucsSelect=null;splitMemory=null;splitSelect=null;
        ModelStore.Entry selected=AppSettings.selected(entries,prefs.getString("selectedModel",""));
        LinearLayout imp=card(list);importCard=imp;imp.addView(label("Импорт ONNX",16,fg,true));imp.addView(label("Модели из каталога UVR, проверенный HTDemucs и собственные классические MDX-Net. Используйте только файлы из надёжных источников.",13,muted,false));action(imp,"Выбрать файл",true,()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),IMPORT));
        spacer(list,10);LinearLayout storage=card(list);storage.addView(label("Загрузки и очистка",16,fg,true));
        storage.addView(label("Отмена сохраняет недокачанные модели. Нажмите «Продолжить» у модели, чтобы докачать.",13,muted,false));
        clearOld=action(storage,"Очистить файлы старше суток",false,()->clean(false));
        clearParts=action(storage,"Удалить незавершённые загрузки",false,()->UiMenus.confirm(this,"Удалить недокачанные модели?","Прогресс загрузки будет потерян. Установленные модели и результаты разделения останутся.", "Удалить",true,()->clean(true),null,null));
        section("Четыре дорожки");
        int have=0;long pending=0,kitRemaining=0;for(int i=0;i<3;i++){ModelCatalog.Item it=ModelCatalog.ITEMS[AppSettings.KIT_ITEMS[i]];if(entry(it.modelHash)!=null)have++;else {pending+=it.size;kitRemaining+=ModelDownloadStore.remaining(this,it.sha256,it.size);}}
        boolean kitReady=have==3,kitSelected=kitReady&&AppSettings.mode(prefs)==1;
        LinearLayout kit=item("Kuielab B · набор", "Вокал, бас и ударные выделяются тремя моделями последовательно; остальные инструменты рассчитываются как остаток.", "MDX-Net · CPU · "+size(81400000L), "Ограничения: нужны все три компонента. Четыре WAV и временные дорожки. Пик в тесте ≈ 0,69 ГиБ. Минимум Android не измерен. Подходит для ограниченной ОЗУ.",kitSelected?"Выбран":kitReady?"Установлен":"Установлено "+have+" из 3",kitSelected);
        if(kitReady){if(!kitSelected)action(kit,"Выбрать набор",true,()->selectMode(1));}
        else {final long missing=pending,remaining=kitRemaining;action(kit,downloadLabel(missing,remaining),true,()->confirmKit(missing,remaining));}
        boolean liteInstalled=SplitDemucsModel.installed(this),liteSelected=liteInstalled&&AppSettings.mode(prefs)==3;
        int liteParts=SplitDemucsModel.installedParts(this);long liteMissing=SplitDemucsModel.missing(this),liteRemaining=SplitDemucsModel.remaining(this);
        LinearLayout lite=item("HTDemucs Lite", "Те же четыре источника HTDemucs: ударные, бас, прочие инструменты и вокал. Девять ONNX-графов обрабатываются последовательно; FP16 активации могут изменить результат; экспорт killameep / StemSplitio.", "ONNX · CPU · "+size(SplitDemucsModel.SIZE), "Ограничения: все 9 частей, предварительно 2 ГиБ доступной ОЗУ; до 4 потоков. Пик настольного теста ≈ 0,90 ГиБ (3 фрагмента). Android ещё не проверен.",liteSelected?"Выбран":liteInstalled?"Установлен":"Установлено "+liteParts+" из 9",liteSelected);
        splitMemory=label("",13,appearance.warning(),true);lite.addView(splitMemory);
        if(liteInstalled){if(!liteSelected)splitSelect=action(lite,"Выбрать HTDemucs Lite",true,()->{if(enoughSplitRam())selectMode(3);});}
        else action(lite,downloadLabel(liteMissing,liteRemaining),true,()->UiMenus.confirm(this,"HTDemucs Lite","Осталось "+size(liteRemaining)+". Части скачиваются по очереди; установленные проверяются.","Продолжить",false,()->begin("HTDemucs Lite",liteRemaining,()->SplitDemucsModel.download(this,stop,this::progress)),null,null));
        if(liteParts>0){Button remove=action(lite,"Удалить",false,()->UiMenus.confirm(this,"Удалить HTDemucs Lite?","Другие модели останутся установленными.","Удалить",true,()->{if(editable()){if(frozenMode(3)){toast("Модель нужна для восстановления задачи");return;}if(!SplitDemucsModel.remove(this))toast("Не удалось удалить все части");render();}},null,null));remove.setTextColor(appearance.danger());if(splitSelect!=null)pair(lite,splitSelect,remove);}
        boolean dInstalled=DemucsModel.installed(this),dSelected=dInstalled&&AppSettings.mode(prefs)==2;
        LinearLayout d=item("HTDemucs", "Одновременное разделение на ударные, бас, прочие инструменты и вокал (гибридный трансформер).", "ONNX · FP16 веса · CPU · "+size(DemucsModel.SIZE), "Ограничения: не менее 4 ГиБ доступной ОЗУ перед стартом, до 4 потоков CPU. Пик в тесте ≈ 4,56 ГиБ. Не гарантируется работа даже при прохождении проверки.",dSelected?"Выбран":dInstalled?"Установлен":"Не установлен",dSelected);
        demucsMemory=label("",13,appearance.warning(),true);d.addView(demucsMemory);
        if(dInstalled){if(!dSelected)demucsSelect=action(d,"Выбрать HTDemucs",true,()->{if(enoughRam())selectMode(2);});Button remove=action(d,"Удалить",false,()->UiMenus.confirm(this,"Удалить HTDemucs?","Другие модели останутся установленными.","Удалить",true,()->{if(editable()){if(frozenMode(2)){toast("Модель нужна для восстановления задачи");return;}if(!DemucsModel.file(this).delete())toast("Не удалось удалить модель");render();}},null,null));remove.setTextColor(appearance.danger());if(demucsSelect!=null)pair(d,demucsSelect,remove);}
        else action(d,downloadLabel(DemucsModel.SIZE,DemucsModel.remaining(this)),true,()->UiMenus.confirm(this,"HTDemucs","Осталось "+size(DemucsModel.remaining(this))+". "+(enoughRam()?"Модель экспериментальная.":"Сейчас недостаточно ОЗУ для обработки. Скачать можно, запустить — нет."),"Продолжить",false,()->begin("HTDemucs",DemucsModel.remaining(this),()->DemucsModel.download(this,stop,this::progress)),null,null));
        section("Вокал и инструментал");
        for(int i=0;i<6;i++)modelCard(ModelCatalog.ITEMS[i],selected);
        section("Компоненты Kuielab B");
        for(int i=6;i<ModelCatalog.ITEMS.length;i++)modelCard(ModelCatalog.ITEMS[i],selected);
        ArrayList<ModelStore.Entry> imported=new ArrayList<>();for(ModelStore.Entry e:entries){boolean known=false;for(ModelCatalog.Item i:ModelCatalog.ITEMS)if(i.modelHash.equals(e.id)){known=true;break;}if(!known)imported.add(e);}
        section("Импортированные модели");
        for(ModelStore.Entry e:imported){
            boolean active=AppSettings.mode(prefs)==0&&selected!=null&&selected.id.equals(e.id);
            String details="ONNX · "+size(e.file.length())+" · FFT "+e.config.fft+" · "+e.config.freq+" × "+e.config.frames;
            String requirements=e.custom()?"Пробный запуск пройден при импорте. 44,1 кГц, hop 1024, от 2 ГиБ доступной ОЗУ; потребление зависит от графа.":"Модель известна каталогу UVR; минимум ОЗУ не измерен.";
            LinearLayout c=item(e.name.replaceFirst("\\.onnx$",""),"MDX-Net: "+MainActivity.stemName(e.config.stem)+" / "+MainActivity.stemName(e.config.other()),details,requirements,active?"Выбрана":"Установлена",active);
            if(e.custom())action(c,"Параметры модели",false,()->editCustom(e));
            installedActions(c,e,active);
        }
        emptyMatches=label("Нет моделей по выбранным условиям",14,muted,false);list.addView(emptyMatches);applyFilter();
        refreshLocks();
    }
    private String description(ModelCatalog.Item it){
        switch(it.name){
            case "UVR Main":return "Универсальная модель для разделения вокала и инструментала.";
            case "Inst HQ 3":return "Акцент на инструментальной дорожке. Подходит для удаления вокала.";
            case "Inst HQ 5":return "Другой вариант выделения инструментала; сравнивайте результат с Inst HQ 3.";
            case "Voc FT":return "Модель с акцентом на выделение вокальной дорожки.";
            case "Kim Vocal 2":return "Альтернативная модель выделения вокала; результат зависит от материала.";
            case "Karaoke 2":return "Караоке-разделение. Распределение бэк-вокала зависит от записи.";
            default:return it.description+". Может использоваться отдельно; возвращает выбранный источник и остаток.";
        }
    }
    private void modelCard(ModelCatalog.Item it,ModelStore.Entry selected){
        ModelStore.Entry e=entry(it.modelHash);boolean active=e!=null&&selected!=null&&AppSettings.mode(prefs)==0&&selected.id.equals(e.id);
        String requirements="Ограничения: 2 дорожки, CPU ARM64. Минимум Android не измерен.";
        int peak=ModelRequirements.referencePeakKiB(it.modelHash);if(peak>0)requirements+=String.format(Locale.ROOT," Пик в тесте ≈ %.2f ГиБ.",peak/1048576d);
        try{ModelConfig cf=ModelConfig.loadHash(this,it.modelHash);requirements+=" Выход: "+MainActivity.stemName(cf.stem)+" / "+MainActivity.stemName(cf.other())+".";}catch(Exception ignored){}
        LinearLayout c=item(it.name,description(it),"MDX-Net · ONNX · "+size(it.size),requirements,active?"Выбрана":e!=null?"Установлена":"Не установлена",active);
        if(e!=null)installedActions(c,e,active);
        else action(c,downloadLabel(it.size,ModelDownloadStore.remaining(this,it.sha256,it.size)),true,()->begin(it.name,ModelDownloadStore.remaining(this,it.sha256,it.size),()->download(it,this::progress)));
    }
    private void installedActions(LinearLayout c,ModelStore.Entry e,boolean active){
        Button pick=null;if(!active)pick=action(c,"Выбрать",true,()->{prefs.edit().putString("selectedModel",e.id).putInt("mode",0).apply();render();toast("Модель выбрана");});
        Button remove=action(c,"Удалить",false,()->UiMenus.confirm(this,"Удалить модель?",e.name+" будет удалена только с устройства.","Удалить",true,()->{if(editable()){if(frozen(e.id)){toast("Модель нужна для восстановления задачи");return;}if(!store.delete(e))toast("Не удалось удалить модель");render();}},null,null));
        remove.setTextColor(appearance.danger());
        if(pick!=null)pair(c,pick,remove);
    }
    private void pair(LinearLayout card,Button a,Button b){
        if(getResources().getConfiguration().screenWidthDp<320||getResources().getConfiguration().fontScale*appearance.text(1)>1.30f)return;
        card.removeView(a);card.removeView(b);LinearLayout line=row();LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-1,1);left.rightMargin=dp(8);line.addView(a,left);line.addView(b,new LinearLayout.LayoutParams(0,-1,1));gapBefore(card,line);
    }
    private void selectMode(int mode){prefs.edit().putInt("mode",mode).apply();render();toast("Режим выбран");}
    interface Work{void run()throws Exception;}
    private boolean startTask(String name,long expected){
        if(!editable())return false;
        if(expected>0&&getFilesDir().getUsableSpace()<ModelRequirements.downloadSpace(expected)){toast("Недостаточно свободного места");return false;}
        busy=true;stop.set(false);
        if(operationCard!=null){if(taskPanel.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)taskPanel.getParent()).removeView(taskPanel);operationCard.addView(taskPanel,new LinearLayout.LayoutParams(-1,-2));}
        taskPanel.setVisibility(View.VISIBLE);taskStatus.setText(name+" · подготовка…");taskProgress.setIndeterminate(false);taskProgress.setProgress(0);refreshLocks();return true;
    }
    private void begin(String name,long expected,Work work){
        if(!startTask(name,expected))return;
        worker.execute(()->{try{work.run();finished("Установка завершена");}catch(Exception|OutOfMemoryError e){finished(stop.get()?"Отменено · сохранённые части можно докачать":"Ошибка: "+message(e));}});
    }
    private String downloadLabel(long total,long remaining){
        if(remaining==0)return "Проверить и установить";
        return (remaining<total?"Продолжить · ":"Скачать · ")+size(remaining);
    }
    private void clean(boolean partial){
        if(!startTask("Очистка",0))return;
        worker.execute(()->{try{long removed=ModelDownloadStore.clear(this,partial);finished("Освобождено "+size(removed));}catch(Exception e){finished("Ошибка: "+message(e));}});
    }
    private void download(ModelCatalog.Item item,Separator.Progress callback)throws Exception{
        synchronized(ModelDownloadStore.LOCK){
            File temp=ModelDownloadStore.ensure(this,item.sha256);
            ModelCatalog.download(item,temp,stop,callback);AudioDecode.check(stop);store.install(temp,item.file);
        }
    }
    private void confirmKit(long bytes,long remaining){
        UiMenus.confirm(this,"Скачать набор Kuielab B?","Осталось "+size(remaining)+" · установленные компоненты не загружаются повторно.","Продолжить",false,()->begin("Kuielab B",remaining,()->{
            long done=0;for(int i=0;i<3;i++){ModelCatalog.Item it=ModelCatalog.ITEMS[AppSettings.KIT_ITEMS[i]];if(entry(it.modelHash)!=null)continue;long before=done;download(it,(p,s)->progress((int)((before+it.size*p/100L)*100/bytes),s));done+=it.size;}
        }),null,null);
    }
    private void progress(int p,String text){runOnUiThread(()->{if(!isDestroyed()){taskStatus.setText(text);taskProgress.setProgress(p);}});}
    private void finished(String text){runOnUiThread(()->{if(!isDestroyed()){busy=false;taskPanel.setVisibility(View.GONE);render();toast(text);}});}
    private String message(Throwable t){return t.getMessage()==null?t.getClass().getSimpleName():t.getMessage();}
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    private String name(Uri u){try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)return c.getString(0);}catch(Exception ignored){}return "model.onnx";}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(request!=IMPORT||result!=RESULT_OK||data==null||data.getData()==null||!editable())return;
        Uri uri=data.getData();String name=name(uri);
        if(!name.toLowerCase(Locale.ROOT).endsWith(".onnx")){toast("Выберите .onnx");return;}
        operationCard=importCard;if(!startTask("Импорт "+name,0))return;
        worker.execute(()->importFile(uri,name));
    }
    private void importFile(Uri uri,String name){
        File tmp=null;
        try{
            tmp=ModelDownloadStore.newImport(this);
            long copied=0;
            try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){
                if(in==null)throw new IOException("Не удалось открыть файл");
                byte[] buf=new byte[65536];int n;
                while((n=in.read(buf))!=-1){
                    AudioDecode.check(stop);copied+=n;
                    if(copied>CustomMdx.MAX_BYTES)throw new IOException("Лимит импорта: 256 МиБ");
                    if((copied%(4*1024*1024))<n){
                        if(getCacheDir().getUsableSpace()<16L*1024*1024)throw new IOException("Недостаточно свободного места");
                        progress((int)(copied*100/CustomMdx.MAX_BYTES),"Копирование · "+size(copied));
                    }
                    out.write(buf,0,n);
                }
            }
            AudioDecode.check(stop);if(copied<=0)throw new IOException("Пустой файл");
            progress(100,"Проверка контрольной суммы…");
            String sha=ModelCatalog.sha256(tmp);AudioDecode.check(stop);
            if(tmp.length()==DemucsModel.SIZE&&DemucsModel.SHA.equals(sha)){
                File dest=DemucsModel.file(this);if(!dest.getParentFile().isDirectory()&&!dest.getParentFile().mkdirs())throw new IOException("Не удалось создать каталог");
                java.nio.file.Files.move(tmp.toPath(),dest.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);finished("HTDemucs установлен");return;
            }
            String tail=ModelConfig.hash(tmp);ModelConfig known=ModelConfig.findHash(this,tail);
            if(known!=null){AudioDecode.check(stop);store.install(tmp,name);finished("Модель UVR установлена");return;}
            android.app.ActivityManager.MemoryInfo ram=RunDiagnostics.memory(this);
            if(!CustomMdx.ram(ram.availMem,ram.lowMemory))throw new IOException("Для проверки пользовательской модели нужно от 2 ГиБ доступной ОЗУ");
            progress(100,"Пробный запуск ONNX · 1 поток CPU…");
            CustomMdx.Shape shape=CustomModelProbe.check(tmp,stop);AudioDecode.check(stop);
            File staged=tmp;tmp=null;
            runOnUiThread(()->{
                if(isDestroyed()||stop.get()){ModelDownloadStore.releaseImport(staged);if(!isDestroyed())finished("Отменено");return;}
                pendingCustom=staged;showCustomForm(name,shape,sha,null);
            });
        }catch(Exception|OutOfMemoryError e){finished(stop.get()?"Отменено":"Ошибка: "+message(e));}
        finally{ModelDownloadStore.releaseImport(tmp);}
    }
    private boolean frozen(String id){RecoveryPlan p=jobs.recovery();return jobs.hasRetry()&&p!=null&&p.usesModel(id,AppSettings.KIT_IDS);}
    private boolean frozenMode(int mode){RecoveryPlan p=jobs.recovery();return jobs.hasRetry()&&p!=null&&p.mode==mode;}
    private void editCustom(ModelStore.Entry entry){
        if(frozen(entry.id)){toast("Сначала завершите или удалите незавершённую задачу этой модели");return;}
        if(!startTask("Параметры",0))return;
        showCustomForm(entry.name,new CustomMdx.Shape(entry.config.freq,entry.config.frames),entry.id,entry);
    }
    private EditText number(LinearLayout form,String title,String hint,String value,boolean decimal){
        form.addView(label(title,14,muted,false));EditText field=new EditText(this);
        field.setTextColor(fg);field.setHintTextColor(muted);UiMenus.font(field,14,false);field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|(decimal?android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL:0));
        editField(field);field.setHint(hint);field.setText(value);
        form.addView(field,new LinearLayout.LayoutParams(-1,-2));return field;
    }
    private void showCustomForm(String name,CustomMdx.Shape shape,String sha,ModelStore.Entry existing){
        if(isDestroyed()||operationCard==null){cancelCustom();return;}
        taskPanel.setVisibility(View.GONE);
        customForm=column();operationCard.addView(customForm,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout form=customForm;
        spacer(form,12);form.addView(label("Параметры MDX-Net",18,fg,true));
        form.addView(label(name+" · [1, 4, "+shape.freq+", "+shape.frames+"]",13,accent,false));
        form.addView(label("Пробный запуск пройден. Убедитесь, что модель использует 44,1 кГц, hop 1024 и комплексный STFT. FFT и тип дорожки нельзя надёжно определить по форме ONNX.",13,muted,false));
        EditText fft=number(form,"FFT (n_fft)","Не менее "+shape.minFft(),existing==null?"":Integer.toString(existing.config.fft),false);
        EditText gain=number(form,"Компенсация (compensate)","0–5, например 1.0",existing==null?"1.0":Float.toString(existing.config.compensation),true);
        form.addView(label("Основная дорожка",14,muted,false));DropdownField stem=new DropdownField(this);
        String[] options=new String[CustomMdx.STEMS.length+1];options[0]="Выберите тип дорожки";
        for(int i=0;i<CustomMdx.STEMS.length;i++)options[i+1]=MainActivity.stemName(CustomMdx.STEMS[i]);
        stem.setItems(options);stem.setSelection(0);
        if(existing!=null)for(int i=0;i<CustomMdx.STEMS.length;i++)if(CustomMdx.STEMS[i].equals(existing.config.stem))stem.setSelection(i+1);
        form.addView(stem);TextView error=label("",13,appearance.warning(),false);form.addView(error);
        Button save=button("Сохранить параметры",true);form.addView(save);Button cancel=button("Отмена",false);form.addView(cancel);cancel.setOnClickListener(v->cancelCustom());
        save.setOnClickListener(v->{
            try{
                if(processing()||frozen(sha))throw new IOException("Изменения недоступны во время выполнения или восстановления задачи");
                int selected=stem.getSelectedItemPosition();if(selected<=0)throw new IllegalArgumentException("Выберите основную дорожку");
                ModelConfig cfg=CustomMdx.config(shape,Integer.parseInt(fft.getText().toString().trim()),Float.parseFloat(gain.getText().toString().trim().replace(',','.')),CustomMdx.STEMS[selected-1]);
                File staged=pendingCustom;pendingCustom=null;customForm=null;form.setVisibility(View.GONE);stem.dismiss();
                taskPanel.setVisibility(View.VISIBLE);taskStatus.setText("Сохранение модели…");
                worker.execute(()->{
                    try{AudioDecode.check(stop);if(existing!=null)store.updateCustom(existing,cfg);else store.installCustom(staged,name,sha,cfg);finished("Параметры сохранены");}
                    catch(Exception|OutOfMemoryError e){finished(stop.get()?"Отменено":"Ошибка: "+message(e));}
                    finally{if(staged!=null)ModelDownloadStore.releaseImport(staged);}
                });
            }catch(Exception e){error.setText(message(e));}
        });
        operationCard.post(()->{if(!isDestroyed())form.requestRectangleOnScreen(new android.graphics.Rect(0,0,form.getWidth(),Math.min(form.getHeight(),dp(400))));});
    }
    private void cancelCustom(){stop.set(true);if(pendingCustom!=null){ModelDownloadStore.releaseImport(pendingCustom);pendingCustom=null;}customForm=null;finished("Отменено");}
    @Override public void onBackPressed(){if(customForm!=null){cancelCustom();return;}if(busy)UiMenus.confirm(this,"Отменить операцию?","Дождитесь завершения либо отмените текущую операцию.","Отменить",true,()->{stop.set(true);taskStatus.setText("Отмена…");},null,null);else finish();}
    @Override protected void onDestroy(){handler.removeCallbacks(tick);stop.set(true);ModelDownloadStore.releaseImport(pendingCustom);worker.shutdownNow();super.onDestroy();}
}
