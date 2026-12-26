package io.leostrange.uvr;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.*;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public final class MixerActivity extends BaseUiActivity {
    private final MixerState state=MixerState.INSTANCE;
    private static final int EXPORT_FOLDER=61;
    private JobStore.Result result;private SeekBar seek;private TextView time,problem,exportMessage;private Button play,exportButton,exportCancel;private TextView mixMode,originalMode,comparisonInfo;private WaveformView referenceWave;
    private ProgressBar exportProgress;private float[] pendingGains;private String pendingId;private int pendingFormat;private DropdownField format,fadeInField,fadeOutField;private float[] pendingPan,pendingEq,pendingParam;private long pendingFadeIn,pendingFadeOut;private TextView loopLabel,loopToggle,meterText;private ProgressBar meterBar;private SpectrumController spectrum;private DropdownField rangeScope;private CheckBox normalizeBox;private long pendingRangeStart,pendingRangeEnd;private boolean pendingNormalize,pendingLimiter,syncMaster;private int pendingCompressor;private DropdownField compressorField;private CheckBox limiterBox;private TextView masterButton;private DropdownField presetField;private EffectPresetLibrary presetLibrary;private List<EffectPresetLibrary.Entry> visiblePresets=Collections.emptyList();private final List<SeekBar> paramSliders=new ArrayList<>();private final List<TextView> paramValues=new ArrayList<>();
    private final List<WaveformView> waves=new ArrayList<>();private final List<SeekBar> levels=new ArrayList<>(),effectSliders=new ArrayList<>();private final List<TextView> effectValues=new ArrayList<>();
    private static final long[] FADE_FRAMES={0,22050,44100,88200,220500};private static final String[] FADE_LABELS={"Выключено","0,5 с","1 с","2 с","5 с"};
    private final List<TextView> values=new ArrayList<>(),mutes=new ArrayList<>(),solos=new ArrayList<>();
    private final ExecutorService waveWorker=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());private boolean dragging;
    private final Runnable savePreset=()->{if(result!=null)state.persistFor(result.id);};
    private void saveSoon(){handler.removeCallbacks(savePreset);handler.postDelayed(savePreset,350);}
    private final Runnable tick=new Runnable(){public void run(){refresh();handler.postDelayed(this,state.playbackSnapshot().playing?150:350);}};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);result=new JobStore(this).result();LinearLayout root=root();header(root,"Микшер","‹ Главная",()->{startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));finish();});
        if(result==null){root.addView(label("Нет готовых дорожек",17,muted,false));return;}
        if(b!=null){pendingId=b.getString("pendingExportId");pendingGains=b.getFloatArray("pendingExportGains");pendingFormat=b.getInt("pendingExportFormat");pendingPan=b.getFloatArray("pendingPan");pendingEq=b.getFloatArray("pendingEq");pendingParam=b.getFloatArray("pendingParam");pendingFadeIn=b.getLong("pendingFadeIn");pendingFadeOut=b.getLong("pendingFadeOut");pendingRangeStart=b.getLong("pendingRangeStart");pendingRangeEnd=b.getLong("pendingRangeEnd");pendingNormalize=b.getBoolean("pendingNormalize");pendingCompressor=b.getInt("pendingCompressor");pendingLimiter=b.getBoolean("pendingLimiter");}
        state.select(result);LinearLayout transport=card(root);TextView title=label(result.source,18,fg,true);title.setMaxLines(2);transport.addView(title);
        LinearLayout compare=row();mixMode=UiMenus.action(this,"Микс",false,false);originalMode=UiMenus.action(this,"Оригинал",false,false);
        compare.addView(mixMode,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams cmp=new LinearLayout.LayoutParams(0,-2,1);cmp.leftMargin=dp(8);compare.addView(originalMode,cmp);transport.addView(compare);
        mixMode.setOnClickListener(v->{state.compare(false);refresh();});originalMode.setOnClickListener(v->{state.compare(true);refresh();});
        comparisonInfo=label("",12,muted,false);transport.addView(comparisonInfo);
        java.io.File reference=ReferenceWave.available(result.files[0].getParentFile(),result.frames);
        if(reference!=null){referenceWave=new WaveformView(this,appearance.light?0xff3f5eaf:0xffa4c6ff);referenceWave.setOnSeek(f->{state.seek(Math.round(f*result.frames));saveSoon();refresh();});transport.addView(referenceWave,new LinearLayout.LayoutParams(-1,dp(40)));
            waveWorker.execute(()->{try{float[] peaks=PcmMixer.peaks(reference,result.frames,256);runOnUiThread(()->{if(!isDestroyed())referenceWave.setPeaks(peaks);});}catch(Exception ignored){}});
        }
        time=label("",14,muted,false);transport.addView(time);
        seek=new SeekBar(this);seek.setMax((int)Math.min(Integer.MAX_VALUE,result.frames*1000/44100));seek.setContentDescription("Общая перемотка");seek.setProgressTintList(ColorStateList.valueOf(accent));seek.setThumbTintList(ColorStateList.valueOf(accent));transport.addView(seek,new LinearLayout.LayoutParams(-1,touch()));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){dragging=true;}
            public void onProgressChanged(SeekBar s,int p,boolean user){if(user){time.setText(format(p)+" / "+format(s.getMax()));float f=p/(float)Math.max(1,s.getMax());for(WaveformView v:waves)v.update(f,true);if(referenceWave!=null)referenceWave.update(f,true);}}
            public void onStopTrackingTouch(SeekBar s){dragging=false;state.seek(PcmMixer.toFrame(s.getProgress(),result.frames));saveSoon();refresh();}
        });
        LinearLayout controls=row();TextView back=UiMenus.action(this,"−10 с",false,false),forward=UiMenus.action(this,"+10 с",false,false);play=button("▶  Играть",true);
        controls.addView(back,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams center=new LinearLayout.LayoutParams(0,-2,2);center.leftMargin=dp(8);center.rightMargin=dp(8);controls.addView(play,center);controls.addView(forward,new LinearLayout.LayoutParams(0,-2,1));transport.addView(controls);
        play.setOnClickListener(v->toggle());back.setOnClickListener(v->jump(-10));forward.setOnClickListener(v->jump(10));
        spacer(transport,8);LinearLayout meterRow=row();meterText=label("Пик: —",13,muted,false);meterRow.addView(meterText,new LinearLayout.LayoutParams(0,-2,1));TextView resetMeter=UiMenus.action(this,"Сброс",false,false);meterRow.addView(resetMeter);transport.addView(meterRow);resetMeter.setOnClickListener(v->{state.clearMeter();refresh();});
        meterBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);meterBar.setMax(60);meterBar.setContentDescription("Пиковый уровень после мастер-эффектов, до ограничения PCM16");gapBefore(transport,meterBar);meterBar.getLayoutParams().height=dp(6);
        TextView spectrumToggle=UiMenus.action(this,"Спектр  ›",false,false);gapBefore(transport,spectrumToggle);
        LinearLayout spectrumPanel=column();spectrumPanel.setVisibility(View.GONE);gapBefore(transport,spectrumPanel);
        SpectrumView spectrumView=new SpectrumView(this);spectrumPanel.addView(spectrumView,new LinearLayout.LayoutParams(-1,Math.max(dp(130),touch()*2)));
        spectrumPanel.addView(label("40 Гц – 20 кГц · уровень по частотам, dBFS",12,muted,false));
        spectrum=new SpectrumController(this,result.id,spectrumView);
        spectrumToggle.setOnClickListener(v->{boolean open=spectrumPanel.getVisibility()!=View.VISIBLE;spectrumPanel.setVisibility(open?View.VISIBLE:View.GONE);spectrumToggle.setText(open?"Спектр  ⌄":"Спектр  ›");spectrum.expanded(open);});

        spacer(transport,8);LinearLayout loopRow=row();TextView a=UiMenus.action(this,"Начало",false,false),z=UiMenus.action(this,"Конец",false,false);loopToggle=UiMenus.action(this,"Повтор",false,false);
        for(TextView v:new TextView[]{a,z,loopToggle}){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(3);lp.rightMargin=dp(3);loopRow.addView(v,lp);}transport.addView(loopRow);
        loopLabel=label("",12,muted,false);transport.addView(loopLabel);
        a.setOnClickListener(v->markLoop(true));z.setOnClickListener(v->markLoop(false));loopToggle.setOnClickListener(v->{if(!state.toggleLoop())Toast.makeText(this,"Фрагмент должен быть не короче 0,25 с",Toast.LENGTH_SHORT).show();saveSoon();refresh();});
        LinearLayout extra=column();LinearLayout effectsCard=card(extra);effectsCard.addView(label("Эффекты микса",18,fg,true));
        TextView fades=UiMenus.action(this,"Плавное начало и конец  ›",false,false);gapBefore(effectsCard,fades);LinearLayout fadesPanel=column();fadesPanel.setVisibility(View.GONE);gapBefore(effectsCard,fadesPanel);
        fades.setOnClickListener(v->togglePanel(fades,fadesPanel,"Плавное начало и конец"));
        fadesPanel.addView(label("Нарастание",13,muted,false));fadeInField=new DropdownField(this);fadeInField.setItems(FADE_LABELS);fadesPanel.addView(fadeInField);
        fadesPanel.addView(label("Затухание",13,muted,false));fadeOutField=new DropdownField(this);fadeOutField.setItems(FADE_LABELS);fadesPanel.addView(fadeOutField);
        fadeInField.setOnSelectionChanged(i->{state.fades(FADE_FRAMES[i],FADE_FRAMES[fadeOutField.getSelectedItemPosition()]);saveSoon();});fadeOutField.setOnSelectionChanged(i->{state.fades(FADE_FRAMES[fadeInField.getSelectedItemPosition()],FADE_FRAMES[i]);saveSoon();});
        masterButton=UiMenus.action(this,"Мастер-эффекты  ›",false,false);gapBefore(effectsCard,masterButton);
        LinearLayout masterPanel=column();masterPanel.setVisibility(View.GONE);gapBefore(effectsCard,masterPanel);
        masterButton.setOnClickListener(v->{masterExpanded=masterPanel.getVisibility()!=View.VISIBLE;masterPanel.setVisibility(masterExpanded?View.VISIBLE:View.GONE);refresh();});
        masterPanel.addView(label("Компрессор",13,muted,false));compressorField=new DropdownField(this);compressorField.setItems(new String[]{"Выключен","Мягкий · 2:1, −12 дБ","Средний · 3:1, −18 дБ","Сильный · 4:1, −24 дБ"});masterPanel.addView(compressorField);
        masterPanel.addView(label("Снижает разницу между тихими и громкими участками.",12,muted,false));
        limiterBox=new CheckBox(this);limiterBox.setText("Лимитер · −1 dBFS");limiterBox.setTextColor(fg);UiMenus.font(limiterBox,14,false);limiterBox.setMinHeight(touch());limiterBox.setButtonTintList(ColorStateList.valueOf(accent));masterPanel.addView(limiterBox);
        masterPanel.addView(label("Ограничивает пики микса. Не меняет исходные дорожки.",12,muted,false));
        compressorField.setOnSelectionChanged(i->{if(!syncMaster){state.master(i,limiterBox.isChecked());saveSoon();refresh();}});
        limiterBox.setOnCheckedChangeListener((v,checked)->{if(!syncMaster){state.master(compressorField.getSelectedItemPosition(),checked);saveSoon();refresh();}});
        LinearLayout memory=row();TextView saveMaster=UiMenus.action(this,"Сохранить пресет",false,false),loadMaster=UiMenus.action(this,"Применить",false,false);memory.addView(saveMaster,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams ml=new LinearLayout.LayoutParams(0,-2,1);ml.leftMargin=dp(8);memory.addView(loadMaster,ml);gapBefore(masterPanel,memory);
        saveMaster.setOnClickListener(v->{MixerState.Snapshot s=state.snapshot();AppSettings.prefs(this).edit().putInt("masterPresetCompressor",s.compressor).putBoolean("masterPresetLimiter",s.limiter).apply();Toast.makeText(this,"Мастер-пресет сохранён",Toast.LENGTH_SHORT).show();});
        loadMaster.setOnClickListener(v->{android.content.SharedPreferences prefs=AppSettings.prefs(this);if(!prefs.contains("masterPresetCompressor")){Toast.makeText(this,"Сначала сохраните пресет",Toast.LENGTH_SHORT).show();return;}state.master(Math.max(0,Math.min(3,prefs.getInt("masterPresetCompressor",0))),prefs.getBoolean("masterPresetLimiter",false));saveSoon();refresh();});
        presetControls(effectsCard);
        spacer(extra,12);LinearLayout exportCard=card(extra);exportCard.addView(label("Экспорт",18,fg,true));
        problem=label("",13,appearance.danger(),false);problem.setVisibility(View.GONE);exportCard.addView(problem);
        format=new DropdownField(this);format.setItems(ExportFormat.labels());format.setSelection(AppSettings.index(AppSettings.prefs(this),"exportFormat",0,ExportFormat.values().length));gapBefore(exportCard,format);format.setOnSelectionChanged(i->AppSettings.prefs(this).edit().putInt("exportFormat",i).apply());
        TextView exportOptions=UiMenus.action(this,"Параметры экспорта  ›",false,false);gapBefore(exportCard,exportOptions);LinearLayout exportPanel=column();exportPanel.setVisibility(View.GONE);gapBefore(exportCard,exportPanel);exportOptions.setOnClickListener(v->togglePanel(exportOptions,exportPanel,"Параметры экспорта"));
        rangeScope=new DropdownField(this);rangeScope.setItems(new String[]{"Весь микс","Отмеченный фрагмент"});exportPanel.addView(rangeScope);rangeScope.setOnSelectionChanged(i->refresh());
        normalizeBox=new CheckBox(this);normalizeBox.setText("Пиковая нормализация −1 dBFS");normalizeBox.setTextColor(fg);UiMenus.font(normalizeBox,14,false);normalizeBox.setMinHeight(touch());normalizeBox.setButtonTintList(ColorStateList.valueOf(accent));exportPanel.addView(normalizeBox);
        exportPanel.addView(label("До +12 дБ усиления. Дополнительный проход анализа. Затухание сохраняет исходную шкалу времени.",12,muted,false));
        exportButton=button("Экспортировать микс",true);exportCard.addView(exportButton);
        exportButton.setOnClickListener(v->chooseMixExport());
        exportCard.addView(label("Экспорт с текущими эффектами, Mute и Solo. Повтор не влияет на экспорт.",12,muted,false));
        exportMessage=label("",13,muted,false);exportCard.addView(exportMessage);exportMessage.setVisibility(View.GONE);
        exportProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);exportProgress.setMax(100);exportCard.addView(exportProgress,new LinearLayout.LayoutParams(-1,dp(12)));exportProgress.setVisibility(View.GONE);
        exportCancel=button("Отменить экспорт",false);exportCard.addView(exportCancel);exportCancel.setVisibility(View.GONE);
        exportCancel.setOnClickListener(v->{MixExportState.Snapshot e=MixExportState.INSTANCE.snapshot();MixExportState.INSTANCE.cancel(e.token);refresh();});
        spacer(root,14);LinearLayout heading=row();heading.addView(label("Дорожки",20,fg,true),new LinearLayout.LayoutParams(0,-2,1));TextView reset=UiMenus.action(this,"Сбросить",false,false);heading.addView(reset);reset.setOnClickListener(v->{state.reset();saveSoon();refresh();});root.addView(heading);spacer(root,8);
        int[] colors=appearance.light?new int[]{accent,0xff3f5eaf,0xffa65311,0xff8151a9}:new int[]{accent,0xff8da8ff,0xffffb578,0xffcda0ff};
        for(int i=0;i<result.stems.length;i++){
            int index=i,color=colors[i];LinearLayout track=card(root);LinearLayout line=row();TextView name=label(MainActivity.stemName(result.stems[i]),17,color,true);line.addView(name,new LinearLayout.LayoutParams(0,-2,1));
            TextView m=UiMenus.action(this,"M",false,false),s=UiMenus.action(this,"S",false,false);m.setContentDescription("Mute · "+name.getText());s.setContentDescription("Solo · "+name.getText());m.setPadding(dp(8),0,dp(8),0);s.setPadding(dp(8),0,dp(8),0);
            LinearLayout.LayoutParams mlp=new LinearLayout.LayoutParams(touch(),-2);mlp.rightMargin=dp(6);line.addView(m,mlp);line.addView(s,new LinearLayout.LayoutParams(touch(),-2));track.addView(line);mutes.add(m);solos.add(s);
            m.setOnClickListener(v->{state.toggleMute(index);saveSoon();refresh();});s.setOnClickListener(v->{state.toggleSolo(index);saveSoon();refresh();});
            WaveformView wave=new WaveformView(this,color);gapBefore(track,wave);wave.getLayoutParams().height=Math.max(touch(),dp(44));waves.add(wave);wave.setOnSeek(f->{state.seek(Math.round(f*result.frames));saveSoon();refresh();});
            LinearLayout volume=row();TextView percent=label("100%",13,muted,true);percent.setGravity(android.view.Gravity.END|android.view.Gravity.CENTER_VERTICAL);SeekBar level=new SeekBar(this);level.setMax(100);level.setContentDescription("Громкость · "+name.getText());level.setProgressTintList(ColorStateList.valueOf(color));level.setThumbTintList(ColorStateList.valueOf(color));volume.addView(level,new LinearLayout.LayoutParams(0,touch(),1));volume.addView(percent,new LinearLayout.LayoutParams(-2,-2));track.addView(volume);levels.add(level);values.add(percent);
            level.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int p,boolean user){if(user){state.volume(index,p/100f);saveSoon();values.get(index).setText(p+"%");}}});
            TextView effects=UiMenus.action(this,"Эквалайзер и баланс  ›",false,false);gapBefore(track,effects);LinearLayout controlsFx=column();controlsFx.setVisibility(View.GONE);gapBefore(track,controlsFx);effects.setOnClickListener(v->togglePanel(effects,controlsFx,"Эквалайзер и баланс"));
            effectControl(controlsFx,index,-1,"Баланс L / R",color);effectControl(controlsFx,index,0,"Низкие · 200 Гц",color);effectControl(controlsFx,index,1,"Средние · 1 кГц",color);effectControl(controlsFx,index,2,"Высокие · 5 кГц",color);
            TextView paramToggle=UiMenus.action(this,"Параметрические полосы  ›",false,false);gapBefore(controlsFx,paramToggle);LinearLayout paramPanel=column();paramPanel.setVisibility(View.GONE);gapBefore(controlsFx,paramPanel);
            paramToggle.setOnClickListener(v->togglePanel(paramToggle,paramPanel,"Параметрические полосы"));
            for(int band=0;band<2;band++){if(band>0)spacer(paramPanel,10);paramPanel.addView(label("Полоса "+(band+1),14,fg,true));paramControl(paramPanel,index,band*3,"Усиление",color);paramControl(paramPanel,index,band*3+1,"Частота",color);paramControl(paramPanel,index,band*3+2,"Добротность Q",color);}

            spacer(root,10);waveWorker.execute(()->{try{float[] peaks=PcmMixer.peaks(result.files[index],result.frames,256);runOnUiThread(()->{if(!isDestroyed())wave.setPeaks(peaks);});}catch(Exception ignored){}});
        }
        root.addView(label("M — заглушить  ·  S — соло",13,muted,false));spacer(root,12);root.addView(extra,new LinearLayout.LayoutParams(-1,-2));
        refresh();
    }
    private void togglePanel(TextView control,LinearLayout content,String title){boolean open=content.getVisibility()!=View.VISIBLE;content.setVisibility(open?View.VISIBLE:View.GONE);control.setText(title+(open?"  ⌄":"  ›"));}
    private void chooseMixExport(){
        if(result==null||new JobStore(this).state().busy()||MixExportState.INSTANCE.snapshot().busy)return;
        MixerState.Snapshot s=state.snapshot();if(!result.id.equals(s.id))return;
        boolean fragment=rangeScope.getSelectedItemPosition()==1;
        if(fragment&&(s.loopStart<0||s.loopEnd>s.frames||s.loopEnd<=s.loopStart||(s.loopStart==0&&s.loopEnd==s.frames))){Toast.makeText(this,"Отметьте начало и конец фрагмента",Toast.LENGTH_SHORT).show();return;}
        pendingRangeStart=fragment?s.loopStart:0;pendingRangeEnd=fragment?s.loopEnd:s.frames;pendingNormalize=normalizeBox.isChecked();
        pendingId=s.id;pendingGains=PcmMixer.gains(s.volumes,s.mute,s.solo);pendingPan=s.pan;pendingEq=s.eq;pendingParam=s.param;pendingFadeIn=s.fadeIn;pendingFadeOut=s.fadeOut;pendingCompressor=s.compressor;pendingLimiter=s.limiter;pendingFormat=format.getSelectedItemPosition();
        Intent pick=AudioExportRequest.folder();
        try{startActivityForResult(pick,EXPORT_FOLDER);}catch(Exception e){pendingId=null;pendingGains=null;Toast.makeText(this,"Выбор папки недоступен",Toast.LENGTH_LONG).show();}
    }
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(request!=EXPORT_FOLDER)return;
        String id=pendingId;float[] gains=pendingGains;pendingId=null;pendingGains=null;
        if(code!=RESULT_OK||data==null||data.getData()==null||id==null||gains==null)return;
        String error;try{error=AudioExportRequest.startMix(this,id,data,new MixDsp.Spec(gains,pendingPan==null?new float[gains.length]:pendingPan,pendingEq==null?new float[gains.length*3]:pendingEq,pendingFadeIn,pendingFadeOut,pendingCompressor,pendingLimiter,pendingParam==null?ParametricEq.defaults(gains.length):pendingParam),ExportFormat.at(pendingFormat),new MixRange(pendingRangeStart,pendingRangeEnd>0?pendingRangeEnd:result.frames,result.frames,pendingNormalize));}catch(IllegalArgumentException ex){error="Некорректные эффекты";}
        if(error!=null)Toast.makeText(this,error,Toast.LENGTH_LONG).show();
        refresh();
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("pendingExportId",pendingId);out.putFloatArray("pendingExportGains",pendingGains);out.putInt("pendingExportFormat",pendingFormat);out.putFloatArray("pendingPan",pendingPan);out.putFloatArray("pendingEq",pendingEq);out.putFloatArray("pendingParam",pendingParam);out.putLong("pendingFadeIn",pendingFadeIn);out.putLong("pendingFadeOut",pendingFadeOut);out.putLong("pendingRangeStart",pendingRangeStart);out.putLong("pendingRangeEnd",pendingRangeEnd);out.putBoolean("pendingNormalize",pendingNormalize);out.putInt("pendingCompressor",pendingCompressor);out.putBoolean("pendingLimiter",pendingLimiter);}
    private void markLoop(boolean start){if(!state.markLoop(start))Toast.makeText(this,"Выберите границы фрагмента не короче 0,25 с",Toast.LENGTH_SHORT).show();saveSoon();refresh();}
    private int fadeIndex(long frames){for(int i=0;i<FADE_FRAMES.length;i++)if(FADE_FRAMES[i]==frames)return i;return 0;}
    private String effectText(int band,int v){return band<0?(v==0?"Центр":(v<0?"L ":"R ")+Math.abs(v)+"%"):(v>0?"+":"")+v+" дБ";}
    private void effectControl(LinearLayout parent,int track,int band,String title,int color){
        LinearLayout row=row();row.addView(label(title,13,muted,false),new LinearLayout.LayoutParams(0,-2,1));TextView value=label("",13,fg,true);row.addView(value);parent.addView(row);
        int middle=band<0?100:12;SeekBar slider=new SeekBar(this);slider.setMax(middle*2);slider.setProgress(middle);slider.setContentDescription(title);slider.setProgressTintList(ColorStateList.valueOf(color));slider.setThumbTintList(ColorStateList.valueOf(color));parent.addView(slider,new LinearLayout.LayoutParams(-1,touch()));
        effectSliders.add(slider);effectValues.add(value);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int progress,boolean user){if(user){int v=progress-middle;if(band<0)state.pan(track,v/100f);else state.eq(track,band,v);value.setText(effectText(band,v));saveSoon();}}});
    }
    private String paramText(int index,int value){
        switch(index%3){case 0:return (value>0?"+":"")+value+" дБ";case 1:return ParametricEq.FREQUENCIES[value]+" Гц";default:return String.format(Locale.ROOT,"%.1f",ParametricEq.Q[value]);}
    }
    private void paramControl(LinearLayout parent,int track,int index,String name,int color){
        LinearLayout row=row();row.addView(label(name,13,muted,false),new LinearLayout.LayoutParams(0,-2,1));TextView value=label("",13,fg,true);row.addView(value);parent.addView(row);
        int kind=index%3,offset=kind==0?12:0;SeekBar slider=new SeekBar(this);slider.setMax(kind==0?24:kind==1?ParametricEq.FREQUENCIES.length-1:ParametricEq.Q.length-1);slider.setContentDescription(name);slider.setProgressTintList(ColorStateList.valueOf(color));slider.setThumbTintList(ColorStateList.valueOf(color));parent.addView(slider,new LinearLayout.LayoutParams(-1,touch()));paramSliders.add(slider);paramValues.add(value);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int progress,boolean user){if(user){int v=progress-offset;state.param(track,index,v);value.setText(paramText(index,v));saveSoon();}}});
    }
    private TextView presetApply,presetRemove;private boolean masterExpanded;
    private void updatePresetList(){
        visiblePresets=presetLibrary.matching(result.stems);List<String> names=new ArrayList<>();for(EffectPresetLibrary.Entry e:visiblePresets)names.add(e.name);if(names.isEmpty())names.add("Нет сохранённых пресетов");presetField.setItems(names);presetField.setEnabled(!visiblePresets.isEmpty());if(presetApply!=null)enabled(presetApply,!visiblePresets.isEmpty());if(presetRemove!=null)enabled(presetRemove,!visiblePresets.isEmpty());
    }
    private void storePresetLibrary(){AppSettings.prefs(this).edit().putString("effectPresetsV1",presetLibrary.encode()).apply();}
    private void presetControls(LinearLayout parent){
        TextView toggle=UiMenus.action(this,"Библиотека эффектов  ›",false,false);gapBefore(parent,toggle);LinearLayout panel=column();panel.setVisibility(View.GONE);gapBefore(parent,panel);toggle.setOnClickListener(v->togglePanel(toggle,panel,"Библиотека эффектов"));
        panel.addView(label("EQ, баланс, затухание и мастер-эффекты. Громкость, Mute, Solo и позиция не меняются.",12,muted,false));
        presetLibrary=EffectPresetLibrary.decode(AppSettings.prefs(this).getString("effectPresetsV1",""));presetField=new DropdownField(this);panel.addView(presetField);updatePresetList();
        LinearLayout actions=row();TextView apply=UiMenus.action(this,"Применить",false,false),remove=UiMenus.action(this,"Удалить",false,false);actions.addView(apply,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(8);actions.addView(remove,lp);gapBefore(panel,actions);presetApply=apply;presetRemove=remove;enabled(apply,!visiblePresets.isEmpty());enabled(remove,!visiblePresets.isEmpty());
        apply.setOnClickListener(v->{int pos=presetField.getSelectedItemPosition();if(pos>=0&&pos<visiblePresets.size()){state.applyEffects(visiblePresets.get(pos).spec);saveSoon();refresh();}});
        remove.setOnClickListener(v->{int pos=presetField.getSelectedItemPosition();if(pos<0||pos>=visiblePresets.size())return;EffectPresetLibrary.Entry entry=visiblePresets.get(pos);UiMenus.confirm(this,"Удалить пресет?","«"+entry.name+"»","Удалить",true,()->{presetLibrary.remove(entry);storePresetLibrary();updatePresetList();},null,null);});
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("Название нового пресета");name.setTextColor(fg);name.setHintTextColor(muted);name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(48)});editField(name);gapBefore(panel,name);
        TextView save=UiMenus.action(this,"Сохранить новый пресет",false,false);gapBefore(panel,save);save.setOnClickListener(v->{try{presetLibrary.add(new EffectPresetLibrary.Entry(name.getText().toString(),result.stems,state.snapshot().spec()));storePresetLibrary();updatePresetList();presetField.setSelection(visiblePresets.size()-1);name.setText("");Toast.makeText(this,"Пресет сохранён",Toast.LENGTH_SHORT).show();}catch(IllegalArgumentException e){Toast.makeText(this,"Укажите уникальное название (до 24 пресетов)",Toast.LENGTH_LONG).show();}});
    }
    private void toggle(){
        if(result==null||new JobStore(this).state().busy())return;
        MixerState.Snapshot s=state.snapshot();Intent i=new Intent(this,MixerService.class).setAction(s.playing?MixerService.PAUSE:MixerService.PLAY);
        try{if(s.playing)startService(i);else startForegroundService(i);}catch(Exception e){state.fail(result.id,"Не удалось запустить плеер: "+e.getMessage());}refresh();
    }
    private void jump(int seconds){MixerState.Snapshot s=state.snapshot();state.seek(s.position+seconds*44100L);saveSoon();refresh();}
    private String format(long ms){long sec=ms/1000;return String.format(Locale.ROOT,"%d:%02d",sec/60,sec%60);}
    private void highlight(TextView t,boolean on){if(t.isSelected()==on)return;t.setBackground(UiMenus.ripple(this,on?accent:appearance.button,10,0));t.setTextColor(on?appearance.onAccent:fg);t.setSelected(on);}
    private void refresh(){
        if(result==null||play==null)return;MixerState.Snapshot s=state.snapshot();if(!result.id.equals(s.id)){finish();return;}
        JobStore jobs=new JobStore(this);JobStore.Result latest=jobs.result();if(latest==null||!result.id.equals(latest.id)){finish();return;}
        MixExportState.Snapshot e=MixExportState.INSTANCE.snapshot();boolean own=result.id.equals(e.job),exporting=own&&e.busy;
        enabled(exportButton,!jobs.state().busy()&&!e.busy);exportButton.setText(exporting?"Экспорт…":rangeScope.getSelectedItemPosition()==1?"Экспортировать фрагмент":"Экспортировать микс");format.setEnabled(!jobs.state().busy()&&!e.busy);rangeScope.setEnabled(!jobs.state().busy()&&!e.busy);normalizeBox.setEnabled(!jobs.state().busy()&&!e.busy);
        exportMessage.setVisibility(own&&!e.message.isEmpty()?View.VISIBLE:View.GONE);exportMessage.setText(exporting?e.message+" "+e.progress+"%":e.message);
        exportProgress.setVisibility(exporting?View.VISIBLE:View.GONE);exportProgress.setProgress(e.progress);
        exportCancel.setVisibility(exporting?View.VISIBLE:View.GONE);enabled(exportCancel,exporting&&!e.cancelling);
        play.setText(s.playing?"Ⅱ  Пауза":"▶  Играть");enabled(play,!jobs.state().busy());problem.setText(s.error);problem.setVisibility(s.error.isEmpty()?View.GONE:View.VISIBLE);
        if(!dragging){seek.setProgress((int)Math.min(Integer.MAX_VALUE,s.ms()));time.setText(format(s.ms())+" / "+format(seek.getMax()));}
        highlight(mixMode,!s.original);highlight(originalMode,s.original);enabled(originalMode,s.referenceAvailable);
        comparisonInfo.setText(s.referenceAvailable?(s.original?"Оригинал · громкости дорожек не применяются":"Микс · текущие настройки дорожек"):"Оригинал недоступен. Разделите файл заново с включённым сохранением оригинала.");
        syncMaster=true;try{if(compressorField.getSelectedItemPosition()!=s.compressor)compressorField.setSelection(s.compressor);if(limiterBox.isChecked()!=s.limiter)limiterBox.setChecked(s.limiter);}finally{syncMaster=false;}
        masterButton.setText("Мастер-эффекты"+(s.compressor!=0||s.limiter?" · включены":"")+(masterExpanded?"  ⌄":"  ›"));
        double db=PeakMeter.db(s.peak);meterBar.setProgress((int)Math.round(Math.max(0,Math.min(60,db+60))));int meterColor=s.clipped>0?appearance.danger():accent;meterBar.setProgressTintList(ColorStateList.valueOf(meterColor));meterText.setTextColor(s.clipped>0?meterColor:muted);meterText.setText("Пик: "+(s.peak<=0?"−∞":String.format(Locale.ROOT,"%.1f",db))+" dBFS"+(s.clipped>0?" · перегруз":""));
        highlight(loopToggle,s.loop);loopLabel.setText("Фрагмент: "+format(s.loopStart*1000/44100)+" — "+format(s.loopEnd*1000/44100)+(s.loop?" · повтор включён":""));
        int fi=fadeIndex(s.fadeIn),fo=fadeIndex(s.fadeOut);if(fadeInField.getSelectedItemPosition()!=fi)fadeInField.setSelection(fi);if(fadeOutField.getSelectedItemPosition()!=fo)fadeOutField.setSelection(fo);
        for(int i=0;i<s.pan.length;i++){for(int k=0;k<4;k++){int v=k==0?Math.round(s.pan[i]*100):Math.round(s.eq[i*3+k-1]),mid=k==0?100:12,idx=i*4+k;SeekBar bar=effectSliders.get(idx);if(bar.getProgress()!=v+mid)bar.setProgress(v+mid);effectValues.get(idx).setText(effectText(k-1,v));}}
        for(int i=0;i<s.param.length;i++){int v=Math.round(s.param[i]),progress=v+(i%3==0?12:0);SeekBar bar=paramSliders.get(i);if(bar.getProgress()!=progress)bar.setProgress(progress);paramValues.get(i).setText(paramText(i,v));}
        float[] effective=PcmMixer.gains(s.volumes,s.mute,s.solo);float progress=s.position/(float)Math.max(1,s.frames);
        if(referenceWave!=null&&!dragging)referenceWave.update(progress,s.original);
        for(int i=0;i<waves.size();i++){if(!dragging)waves.get(i).update(progress,!s.original&&effective[i]>0);highlight(mutes.get(i),s.mute[i]);highlight(solos.get(i),s.solo[i]);int n=Math.round(s.volumes[i]*100);if(levels.get(i).getProgress()!=n)levels.get(i).setProgress(n);values.get(i).setText(n+"%");}
    }
    @Override protected void onResume(){super.onResume();if(spectrum!=null)spectrum.resumed(true);}
    @Override protected void onPause(){if(spectrum!=null)spectrum.resumed(false);super.onPause();}
    @Override protected void onStart(){super.onStart();handler.removeCallbacks(tick);handler.post(tick);}
    @Override protected void onStop(){handler.removeCallbacks(tick);handler.removeCallbacks(savePreset);savePreset.run();super.onStop();}
    @Override protected void onDestroy(){if(spectrum!=null)spectrum.close();handler.removeCallbacks(tick);handler.removeCallbacks(savePreset);if(format!=null)format.dismiss();if(rangeScope!=null)rangeScope.dismiss();if(compressorField!=null)compressorField.dismiss();if(presetField!=null)presetField.dismiss();if(fadeInField!=null)fadeInField.dismiss();if(fadeOutField!=null)fadeOutField.dismiss();waveWorker.shutdownNow();super.onDestroy();}
}
