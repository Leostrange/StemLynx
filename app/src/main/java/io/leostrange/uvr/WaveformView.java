package io.leostrange.uvr;
import android.content.Context;
import android.graphics.*;
import android.view.View;

final class WaveformView extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final int color;
    private float[] peaks;private float position;private boolean audible=true;
    WaveformView(Context c,int color){super(c);this.color=color;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void setPeaks(float[] v){peaks=v;invalidate();}
    void update(float pos,boolean active){position=pos;audible=active;invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float w=getWidth(),h=getHeight(),mid=h/2;
        p.setColor(0xff263445);c.drawRoundRect(0,0,w,h,UiMenus.dp(getContext(),8),UiMenus.dp(getContext(),8),p);
        if(peaks!=null&&peaks.length>0){
            float step=w/peaks.length;p.setStrokeWidth(Math.max(1,step*.66f));p.setStrokeCap(Paint.Cap.ROUND);
            for(int i=0;i<peaks.length;i++){float x=(i+.5f)*step,amp=Math.max(1,peaks[i]*h*.44f);p.setColor(color);p.setAlpha(audible?(x<=w*position?255:125):48);c.drawLine(x,mid-amp,x,mid+amp,p);}
        }else{p.setColor(0xff435365);p.setStrokeWidth(1);c.drawLine(1,mid,w-1,mid,p);}
        p.setColor(0xffeff5f8);p.setStrokeWidth(UiMenus.dp(getContext(),1));c.drawLine(w*position,0,w*position,h,p);
    }
}
