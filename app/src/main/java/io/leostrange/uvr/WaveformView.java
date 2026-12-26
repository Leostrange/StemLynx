package io.leostrange.uvr;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.MotionEvent;
import java.util.function.DoubleConsumer;

final class WaveformView extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final int color;
    private float[] peaks;private float position;private boolean audible=true;private DoubleConsumer seek;private float downX,downY;
    WaveformView(Context c,int color){super(c);this.color=color;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void setOnSeek(DoubleConsumer listener){seek=listener;setClickable(listener!=null);}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(seek==null)return super.onTouchEvent(e);
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){downX=e.getX();downY=e.getY();return true;}
        if(e.getActionMasked()==MotionEvent.ACTION_UP){if(Math.abs(e.getY()-downY)<UiMenus.dp(getContext(),24)&&Math.abs(e.getX()-downX)<UiMenus.dp(getContext(),24)){seek.accept(Math.max(0,Math.min(1,e.getX()/Math.max(1,getWidth()))));performClick();}return true;}
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    void setPeaks(float[] v){peaks=v;invalidate();}
    void update(float pos,boolean active){if(position==pos&&audible==active)return;position=pos;audible=active;invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float w=getWidth(),h=getHeight(),mid=h/2;
        p.setColor(UiAppearance.of(getContext()).field);c.drawRoundRect(0,0,w,h,UiMenus.dp(getContext(),8),UiMenus.dp(getContext(),8),p);
        if(peaks!=null&&peaks.length>0){
            int bars=Math.max(1,Math.min(peaks.length,(int)(w/Math.max(2,UiMenus.dp(getContext(),2.5f)))));
            float step=w/bars;p.setStrokeWidth(Math.max(1,step*.62f));p.setStrokeCap(Paint.Cap.ROUND);
            for(int i=0;i<bars;i++){
                float value=0;for(int j=i*peaks.length/bars;j<(i+1)*peaks.length/bars;j++)value=Math.max(value,peaks[j]);
                float x=(i+.5f)*step,amp=Math.max(1,value*h*.44f);p.setColor(color);p.setAlpha(audible?(x<=w*position?255:125):48);c.drawLine(x,mid-amp,x,mid+amp,p);
            }
        }else{p.setColor(UiAppearance.of(getContext()).border);p.setStrokeWidth(1);c.drawLine(1,mid,w-1,mid,p);}
        p.setColor(UiAppearance.of(getContext()).fg);p.setStrokeWidth(UiMenus.dp(getContext(),1));c.drawLine(w*position,0,w*position,h,p);
    }
}
