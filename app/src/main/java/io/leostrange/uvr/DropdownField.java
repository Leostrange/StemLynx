package io.leostrange.uvr;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;

/** A full-width field with an anchored, rounded popup. */
final class DropdownField extends LinearLayout {
    private final TextView label;
    private final Chevron chevron;
    private final List<String> items=new ArrayList<>();
    private int selected=-1;
    private PopupWindow popup;
    private IntConsumer listener;
    DropdownField(Context c){
        super(c);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
        setPadding(UiMenus.dp(c,12),UiMenus.dp(c,6),UiMenus.dp(c,12),UiMenus.dp(c,6));setMinimumHeight(UiMenus.touch(c));
        setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
        setBackground(UiMenus.ripple(c,UiMenus.FIELD,14,UiMenus.BORDER));
        label=UiMenus.text(c,"",15,UiMenus.TEXT);label.setMaxLines(2);label.setEllipsize(TextUtils.TruncateAt.END);
        addView(label,new LayoutParams(0,-2,1));
        chevron=new Chevron(c);LayoutParams arrowParams=new LayoutParams(UiMenus.dp(c,24),UiMenus.dp(c,24));arrowParams.leftMargin=UiMenus.dp(c,8);addView(chevron,arrowParams);
        setClickable(true);setFocusable(true);setOnClickListener(v->open());
        update();
    }
    void setItems(String[] values){setItems(Arrays.asList(values));}
    void setItems(List<String> values){
        dismiss();items.clear();items.addAll(values);selected=items.isEmpty()?-1:Math.max(0,Math.min(selected,items.size()-1));update();
    }
    void setSelection(int position){
        if(position<0||position>=items.size())return;
        selected=position;update();
    }
    int getSelectedItemPosition(){return selected;}
    String getSelectedItem(){return selected>=0&&selected<items.size()?items.get(selected):null;}
    void setOnSelectionChanged(IntConsumer listener){this.listener=listener;}
    private void update(){
        String value=getSelectedItem();label.setText(value==null?"—":value);
        setContentDescription((value==null?"Нет вариантов":value)+", раскрыть список");
    }
    private void open(){
        if(!isEnabled()||items.isEmpty())return;
        if(popup!=null&&popup.isShowing()){dismiss();return;}
        List<UiMenus.Option> options=new ArrayList<>();for(String item:items)options.add(new UiMenus.Option(item));
        chevron.expanded=true;chevron.invalidate();
        popup=UiMenus.show(this,options,selected,index->{setSelection(index);if(listener!=null)listener.accept(index);},()->{popup=null;chevron.expanded=false;chevron.invalidate();});
        if(popup==null){chevron.expanded=false;chevron.invalidate();}
    }
    void dismiss(){if(popup!=null){PopupWindow previous=popup;popup=null;previous.dismiss();}}
    @Override public CharSequence getAccessibilityClassName(){return "android.widget.Spinner";}
    @Override public void setEnabled(boolean enabled){super.setEnabled(enabled);setAlpha(enabled?1f:.48f);if(!enabled)dismiss();}
    @Override protected void onDetachedFromWindow(){dismiss();super.onDetachedFromWindow();}
    static final class Chevron extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final Path path=new Path();boolean expanded;
        Chevron(Context c){super(c);paint.setColor(UiAppearance.of(c).muted);paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeWidth(UiMenus.dp(c,2));setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,dx=getWidth()*.22f,dy=getHeight()*.13f;path.reset();path.moveTo(x-dx,y+(expanded?dy:-dy));path.lineTo(x,y+(expanded?-dy:dy));path.lineTo(x+dx,y+(expanded?dy:-dy));c.drawPath(path,paint);}
    }
}
