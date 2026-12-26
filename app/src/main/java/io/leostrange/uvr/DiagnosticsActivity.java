package io.leostrange.uvr;

import android.os.Bundle;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Typeface;
import android.widget.*;

public final class DiagnosticsActivity extends BaseUiActivity {
    @Override public void onCreate(Bundle b){
        super.onCreate(b);String trace=RunDiagnostics.read(this);
        LinearLayout root=root();header(root,"Диагностика","‹ Назад",this::finish);
        root.addView(label("Последняя обработка · локальный журнал без имён файлов и аудио.",13,muted,false));
        Button copy=button("Копировать журнал",true);root.addView(copy);enabled(copy,!trace.isEmpty());
        copy.setOnClickListener(v->{ClipboardManager c=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);c.setPrimaryClip(ClipData.newPlainText("StemLynx diagnostics",trace));Toast.makeText(this,"Скопировано",Toast.LENGTH_SHORT).show();});
        spacer(root,10);LinearLayout card=card(root);
        TextView log=label(trace.isEmpty()?"Нет данных последней обработки":trace,12,fg,false);log.setTypeface(Typeface.MONOSPACE);log.setTextIsSelectable(true);card.addView(log,new LinearLayout.LayoutParams(-1,-2));
    }
}
