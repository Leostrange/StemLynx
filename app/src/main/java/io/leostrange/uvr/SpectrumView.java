package io.leostrange.uvr;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Arrays;

/** A lightweight log-frequency spectrum; no animation timers or allocations in onDraw. */
final class SpectrumView extends View {
    private static final String[] DB_LABELS={"0","-24","-48","-72"};
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] values=new float[SpectrumAnalyzer.BANDS];
    private final float density;private boolean empty=true;
    SpectrumView(Context c){super(c);density=c.getResources().getDisplayMetrics().density;Arrays.fill(values,SpectrumAnalyzer.FLOOR);setContentDescription("Спектральный анализатор микса, логарифмическая шкала 40 Гц — 20 кГц");}
    void show(float[] db){for(int i=0;i<values.length;i++)values[i]=empty?db[i]:Math.max(db[i],values[i]-9);empty=false;invalidate();}
    void clear(){if(empty)return;empty=true;Arrays.fill(values,SpectrumAnalyzer.FLOOR);invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float w=getWidth(),h=getHeight(),left=35*density,right=w-9*density,top=10*density,bottom=h-23*density;
        if(right<=left||bottom<=top)return;
        p.setColor(UiAppearance.of(getContext()).field);c.drawRoundRect(0,0,w,h,10*density,10*density,p);
        p.setStrokeWidth(density);p.setTextSize(10*density);p.setTextAlign(Paint.Align.RIGHT);
        for(int db=0;db>=-72;db-=24){float y=top+(bottom-top)*(-db/72f);p.setColor(UiAppearance.of(getContext()).border);c.drawLine(left,y,right,y,p);p.setColor(UiAppearance.of(getContext()).muted);c.drawText(DB_LABELS[-db/24],left-5*density,y+3*density,p);}
        float step=(right-left)/values.length;
        for(int i=0;i<values.length;i++){float value=Math.max(0,Math.min(1,(values[i]-SpectrumAnalyzer.FLOOR)/-SpectrumAnalyzer.FLOOR));float y=bottom-value*(bottom-top);p.setColor(i<8?UiAppearance.of(getContext()).accent:i<22?(UiAppearance.of(getContext()).light?0xff247b91:0xff77c4d7):(UiAppearance.of(getContext()).light?0xff4c64b0:0xff9aaef7));if(value>0)c.drawRoundRect(left+i*step+step*.12f,y,left+(i+1)*step-step*.12f,bottom,2*density,2*density,p);}
        p.setColor(UiAppearance.of(getContext()).muted);p.setTextAlign(Paint.Align.CENTER);c.drawText("50",left+step*1.5f,h-6*density,p);c.drawText("200",left+(right-left)*.26f,h-6*density,p);c.drawText("1k",left+(right-left)*.52f,h-6*density,p);c.drawText("5k",left+(right-left)*.78f,h-6*density,p);p.setTextAlign(Paint.Align.RIGHT);c.drawText("20k",right,h-6*density,p);
    }
}
