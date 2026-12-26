package io.leostrange.uvr;

import android.content.Intent;
import android.content.UriPermission;
import android.net.Uri;
import android.content.res.ColorStateList;
import android.os.*;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public final class MixerActivity extends BaseUiActivity {
    private final MixerState state=MixerState.INSTANCE;
    private static final int EXPORT_FOLDER=61;
    private JobStore.Result result;private SeekBar seek;private TextView time,problem,exportMessage;private Button play,exportButton,exportCancel;
    private ProgressBar exportProgress;private float[] pendingGains;private String pendingId;
    private final List<WaveformView> waves=new ArrayList<>();private final List<SeekBar> levels=new ArrayList<>();
    private final List<TextView> values=new ArrayList<>(),mutes=new ArrayList<>(),solos=new ArrayList<>();
    private final ExecutorService waveWorker=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());private boolean dragging;
    private final Runnable tick=new Runnable(){public void run(){refresh();handler.postDelayed(this,150);}};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);result=new JobStore(this).result();LinearLayout root=root();header(root,"Микшер","‹ Главная",()->{startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));finish();});
        if(result==null){root.addView(label("Нет готовых дорожек",17,muted,false));return;}
        if(b!=null){pendingId=b.getString("pendingExportId");pendingGains=b.getFloatArray("pendingExportGains");}
        state.select(result);LinearLayout transport=card(root);TextView title=label(result.source,18,fg,true);title.setMaxLines(2);transport.addView(title);
        time=label("",14,muted,false);transport.addView(time);
        seek=new SeekBar(this);seek.setMax((int)Math.min(Integer.MAX_VALUE,result.frames*1000/44100));seek.setContentDescription("Общая перемотка");transport.addView(seek,new LinearLayout.LayoutParams(-1,dp(48)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){dragging=true;}
            public void onProgressChanged(SeekBar s,int p,boolean user){if(user){time.setText(format(p)+" / "+format(s.getMax()));float f=p/(float)Math.max(1,s.getMax());for(WaveformView v:waves)v.update(f,true);}}
            public void onStopTrackingTouch(SeekBar s){dragging=false;state.seek(PcmMixer.toFrame(s.getProgress(),result.frames));refresh();}
        });
        LinearLayout controls=row();TextView back=UiMenus.action(this,"−10 с",false,false),forward=UiMenus.action(this,"+10 с",false,false);play=button("▶  Играть",true);
        controls.addView(back,new LinearLayout.LayoutParams(0,dp(48),1));LinearLayout.LayoutParams center=new LinearLayout.LayoutParams(0,dp(48),2);center.leftMargin=dp(8);center.rightMargin=dp(8);controls.addView(play,center);controls.addView(forward,new LinearLayout.LayoutParams(0,dp(48),1));transport.addView(controls);
        play.setOnClickListener(v->toggle());back.setOnClickListener(v->jump(-10));forward.setOnClickListener(v->jump(10));
        problem=label("",13,0xffffa7a7,false);problem.setVisibility(View.GONE);transport.addView(problem);
        exportButton=button("Экспортировать микс · WAV",false);transport.addView(exportButton);
        exportButton.setOnClickListener(v->chooseMixExport());
        transport.addView(label("Весь трек с текущими громкостями, Mute и Solo.",12,muted,false));
        exportMessage=label("",13,muted,false);transport.addView(exportMessage);exportMessage.setVisibility(View.GONE);
        exportProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);exportProgress.setMax(100);transport.addView(exportProgress,new LinearLayout.LayoutParams(-1,dp(12)));exportProgress.setVisibility(View.GONE);
        exportCancel=button("Отменить экспорт",false);transport.addView(exportCancel);exportCancel.setVisibility(View.GONE);
        exportCancel.setOnClickListener(v->{MixExportState.Snapshot e=MixExportState.INSTANCE.snapshot();MixExportState.INSTANCE.cancel(e.token);refresh();});
        spacer(root,14);LinearLayout heading=row();heading.addView(label("Дорожки",20,fg,true),new LinearLayout.LayoutParams(0,-2,1));TextView reset=UiMenus.action(this,"Сбросить",false,false);heading.addView(reset);reset.setOnClickListener(v->{state.reset();refresh();});root.addView(heading);spacer(root,8);
        int[] colors={0xff60e7be,0xff8da8ff,0xffffb578,0xffcda0ff};
        for(int i=0;i<result.stems.length;i++){
            int index=i,color=colors[i];LinearLayout track=card(root);LinearLayout line=row();TextView name=label(MainActivity.stemName(result.stems[i]),17,color,true);line.addView(name,new LinearLayout.LayoutParams(0,-2,1));
            TextView m=UiMenus.action(this,"M",false,false),s=UiMenus.action(this,"S",false,false);m.setContentDescription("Mute · "+name.getText());s.setContentDescription("Solo · "+name.getText());m.setPadding(dp(8),0,dp(8),0);s.setPadding(dp(8),0,dp(8),0);
            LinearLayout.LayoutParams mlp=new LinearLayout.LayoutParams(dp(42),dp(44));mlp.rightMargin=dp(6);line.addView(m,mlp);line.addView(s,new LinearLayout.LayoutParams(dp(42),dp(44)));track.addView(line);mutes.add(m);solos.add(s);
            m.setOnClickListener(v->{state.toggleMute(index);refresh();});s.setOnClickListener(v->{state.toggleSolo(index);refresh();});
            WaveformView wave=new WaveformView(this,color);track.addView(wave,new LinearLayout.LayoutParams(-1,dp(52)));waves.add(wave);
            LinearLayout volume=row();TextView percent=label("100%",13,muted,true);percent.setGravity(android.view.Gravity.END|android.view.Gravity.CENTER_VERTICAL);SeekBar level=new SeekBar(this);level.setMax(100);level.setContentDescription("Громкость · "+name.getText());level.setProgressTintList(ColorStateList.valueOf(color));level.setThumbTintList(ColorStateList.valueOf(color));volume.addView(level,new LinearLayout.LayoutParams(0,dp(48),1));volume.addView(percent,new LinearLayout.LayoutParams(dp(54),-2));track.addView(volume);levels.add(level);values.add(percent);
            level.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int p,boolean user){if(user){state.volume(index,p/100f);values.get(index).setText(p+"%");}}});
            spacer(root,10);waveWorker.execute(()->{try{float[] peaks=PcmMixer.peaks(result.files[index],result.frames,128);runOnUiThread(()->{if(!isDestroyed())wave.setPeaks(peaks);});}catch(Exception ignored){}});
        }
        root.addView(label("M — заглушить  ·  S — соло",13,muted,false));
        refresh();
    }
    private void chooseMixExport(){
        if(result==null||new JobStore(this).state().busy()||MixExportState.INSTANCE.snapshot().busy)return;
        MixerState.Snapshot s=state.snapshot();if(!result.id.equals(s.id))return;
        pendingId=s.id;pendingGains=PcmMixer.gains(s.volumes,s.mute,s.solo);
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(pick,EXPORT_FOLDER);}catch(Exception e){pendingId=null;pendingGains=null;Toast.makeText(this,"Выбор папки недоступен",Toast.LENGTH_LONG).show();}
    }
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(request!=EXPORT_FOLDER)return;
        String id=pendingId;float[] gains=pendingGains;pendingId=null;pendingGains=null;
        if(code!=RESULT_OK||data==null||data.getData()==null||id==null||gains==null)return;
        JobStore jobs=new JobStore(this);JobStore.Result latest=jobs.result();
        if(latest==null||!id.equals(latest.id)||jobs.state().busy()||SeparationService.activeId!=null||gains.length!=latest.files.length){Toast.makeText(this,"Исходные дорожки изменились",Toast.LENGTH_LONG).show();return;}
        MixExportState exports=MixExportState.INSTANCE;String token=exports.begin(id);if(token==null){refresh();return;}
        Uri tree=data.getData();int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION),held=0,release=0;
        try{
            for(UriPermission permission:getContentResolver().getPersistedUriPermissions())if(tree.equals(permission.getUri())){
                if(permission.isReadPermission())held|=Intent.FLAG_GRANT_READ_URI_PERMISSION;
                if(permission.isWritePermission())held|=Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
            }
            if(flags!=0){getContentResolver().takePersistableUriPermission(tree,flags);release=flags&~held;}
        }catch(SecurityException ignored){}
        Intent start=new Intent(this,MixExportService.class).setAction(MixExportService.START).setData(tree).addFlags(flags)
            .putExtra("token",token).putExtra("gains",gains).putExtra("release",release);
        try{startForegroundService(start);}catch(Exception e){
            if(release!=0)try{getContentResolver().releasePersistableUriPermission(tree,release);}catch(Exception ignored){}
            exports.finish(token,false,"Не удалось запустить экспорт: "+e.getMessage());
        }
        refresh();
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("pendingExportId",pendingId);out.putFloatArray("pendingExportGains",pendingGains);}
    private void toggle(){
        if(result==null||new JobStore(this).state().busy())return;
        MixerState.Snapshot s=state.snapshot();Intent i=new Intent(this,MixerService.class).setAction(s.playing?MixerService.PAUSE:MixerService.PLAY);
        try{if(s.playing)startService(i);else startForegroundService(i);}catch(Exception e){state.fail(result.id,"Не удалось запустить плеер: "+e.getMessage());}refresh();
    }
    private void jump(int seconds){MixerState.Snapshot s=state.snapshot();state.seek(s.position+seconds*44100L);refresh();}
    private String format(long ms){long sec=ms/1000;return String.format(Locale.ROOT,"%d:%02d",sec/60,sec%60);}
    private void highlight(TextView t,boolean on){if(t.isSelected()==on)return;t.setBackground(UiMenus.ripple(this,on?accent:0xff2a384a,10,0));t.setTextColor(on?bg:fg);t.setSelected(on);}
    private void refresh(){
        if(result==null||play==null)return;MixerState.Snapshot s=state.snapshot();if(!result.id.equals(s.id)){finish();return;}
        JobStore jobs=new JobStore(this);JobStore.Result latest=jobs.result();if(latest==null||!result.id.equals(latest.id)){finish();return;}
        MixExportState.Snapshot e=MixExportState.INSTANCE.snapshot();boolean own=result.id.equals(e.job),exporting=own&&e.busy;
        enabled(exportButton,!jobs.state().busy()&&!e.busy);exportButton.setText(exporting?"Экспорт микса…":"Экспортировать микс · WAV");
        exportMessage.setVisibility(own&&!e.message.isEmpty()?View.VISIBLE:View.GONE);exportMessage.setText(exporting?e.message+" "+e.progress+"%":e.message);
        exportProgress.setVisibility(exporting?View.VISIBLE:View.GONE);exportProgress.setProgress(e.progress);
        exportCancel.setVisibility(exporting?View.VISIBLE:View.GONE);enabled(exportCancel,exporting&&!e.cancelling);
        play.setText(s.playing?"Ⅱ  Пауза":"▶  Играть");enabled(play,!jobs.state().busy());problem.setText(s.error);problem.setVisibility(s.error.isEmpty()?View.GONE:View.VISIBLE);
        if(!dragging){seek.setProgress((int)Math.min(Integer.MAX_VALUE,s.ms()));time.setText(format(s.ms())+" / "+format(seek.getMax()));}
        float[] effective=PcmMixer.gains(s.volumes,s.mute,s.solo);float progress=s.position/(float)Math.max(1,s.frames);
        for(int i=0;i<waves.size();i++){if(!dragging)waves.get(i).update(progress,effective[i]>0);highlight(mutes.get(i),s.mute[i]);highlight(solos.get(i),s.solo[i]);int n=Math.round(s.volumes[i]*100);if(levels.get(i).getProgress()!=n)levels.get(i).setProgress(n);values.get(i).setText(n+"%");}
    }
    @Override protected void onStart(){super.onStart();handler.removeCallbacks(tick);handler.post(tick);}
    @Override protected void onStop(){handler.removeCallbacks(tick);super.onStop();}
    @Override protected void onDestroy(){handler.removeCallbacks(tick);waveWorker.shutdownNow();super.onDestroy();}
}
