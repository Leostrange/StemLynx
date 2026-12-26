package io.leostrange.uvr;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.text.DateFormat;
import java.util.*;

/** Readable local results, independent of the currently selected audio input. */
public final class HistoryActivity extends BaseUiActivity {
    private JobStore jobs;private LinearLayout items;private TextView usage;private int visible=30;private boolean wasBusy;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){boolean b=busy();if(b!=wasBusy)render();handler.postDelayed(this,800);}};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);jobs=new JobStore(this);
        LinearLayout root=root();header(root,"История","‹ Назад",this::finish);
        LinearLayout storage=card(root);storage.addView(label("Хранилище результатов",18,fg,true));usage=label("",14,muted,false);storage.addView(usage);
        storage.addView(label("Готовые дорожки хранятся локально. Удаление здесь не затрагивает файлы, экспортированные в другие папки.",13,muted,false));
        spacer(root,14);items=column();root.addView(items);
    }
    @Override protected void onResume(){super.onResume();render();handler.removeCallbacks(tick);handler.post(tick);}
    @Override protected void onPause(){handler.removeCallbacks(tick);super.onPause();}
    private boolean busy(){return jobs.state().busy()||SeparationService.activeId!=null||MixExportState.INSTANCE.snapshot().busy;}
    private String size(long n){return n>=1073741824L?String.format(Locale.ROOT,"%.2f ГиБ",n/1073741824d):String.format(Locale.ROOT,"%.1f МиБ",n/1048576d);}
    private String duration(long frames){long s=frames/44100;return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);}
    private void render(){
        if(items==null)return;wasBusy=busy();items.removeAllViews();
        List<ResultHistory.Entry> list;
        try{list=jobs.history();}catch(Exception e){usage.setText("Не удалось прочитать историю: "+e.getMessage());return;}
        usage.setText("Результатов: "+list.size()+" · "+size(jobs.historyBytes())+"\nСвободно: "+size(jobs.availableBytes()));
        if(wasBusy)items.addView(label("Идёт обработка или экспорт. Управление доступно после завершения.",13,accent,false));
        if(list.isEmpty()){items.addView(label("История пока пуста",18,fg,true));return;}
        JobStore.Result active=jobs.result();DateFormat date=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT);
        for(int i=0;i<Math.min(visible,list.size());i++){
            ResultHistory.Entry e=list.get(i);LinearLayout card=card(items);
            TextView title=label(e.source,17,fg,true);title.setMaxLines(2);card.addView(title);
            card.addView(label(date.format(new Date(e.created))+" · "+duration(e.frames)+" · "+e.stems.length+" дорожки · "+size(e.bytes()),13,muted,false));
            if(!e.complete)card.addView(label("Файлы отсутствуют или повреждены",13,0xffffad9f,false));
            else if(active!=null&&e.id.equals(active.id))card.addView(label("Текущий результат",13,accent,false));
            LinearLayout actions=row();Button open=button("Открыть в микшере",true),remove=button("Удалить",false);
            actions.addView(open,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams gap=new LinearLayout.LayoutParams(-2,-2);gap.leftMargin=dp(8);actions.addView(remove,gap);card.addView(actions);
            enabled(open,!wasBusy&&e.complete);enabled(remove,!wasBusy);
            open.setOnClickListener(v->open(e));remove.setOnClickListener(v->confirmDelete(e));spacer(items,10);
        }
        if(visible<list.size()){Button more=button("Показать ещё",false);items.addView(more);more.setOnClickListener(v->{visible+=30;render();});}
    }
    private void open(ResultHistory.Entry e){
        if(busy()){render();return;}
        JobStore.Result old=jobs.result();
        if(old==null||!e.id.equals(old.id)){
            MixerState.INSTANCE.pause();stopService(new Intent(this,MixerService.class));
        }
        if(!jobs.selectHistory(e.id)){Toast.makeText(this,"Результат недоступен",Toast.LENGTH_LONG).show();render();return;}
        JobStore.Result r=jobs.result();if(r==null){render();return;}MixerState.INSTANCE.select(r);
        startActivity(new Intent(this,MixerActivity.class));finish();
    }
    private void confirmDelete(ResultHistory.Entry e){
        if(busy()){render();return;}
        Dialog d=new Dialog(this);d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body=column();body.setPadding(dp(20),dp(20),dp(20),dp(20));body.setBackground(UiMenus.shape(this,panel,24,UiMenus.BORDER));
        body.addView(label("Удалить результат?",20,fg,true));
        body.addView(label(e.source+"\nЛокальные дорожки будут удалены. Экспортированные копии не изменятся.",14,muted,false));
        Button yes=button("Удалить",false);yes.setTextColor(0xffffad9f);body.addView(yes);
        Button no=button("Отмена",true);body.addView(no);no.setOnClickListener(v->d.dismiss());
        yes.setOnClickListener(v->{d.dismiss();if(busy()){render();return;}JobStore.Result old=jobs.result();
            if(old!=null&&e.id.equals(old.id)){MixerState.INSTANCE.pause();stopService(new Intent(this,MixerService.class));}
            boolean deleted=jobs.removeHistory(e.id);JobStore.Result selected=jobs.result();
            if(selected==null)MixerState.INSTANCE.clear();else if(old==null||!selected.id.equals(old.id))MixerState.INSTANCE.select(selected);
            Toast.makeText(this,deleted?"Результат удалён":"Не удалось удалить результат полностью",Toast.LENGTH_LONG).show();render();
        });
        d.setContentView(body);d.show();Window w=d.getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setDimAmount(.22f);w.setLayout(Math.min(dp(440),getResources().getDisplayMetrics().widthPixels-dp(40)),-2);}
    }
}
