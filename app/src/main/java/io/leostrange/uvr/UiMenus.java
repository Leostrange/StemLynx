package io.leostrange.uvr;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import java.util.function.IntConsumer;

/** Shared app-specific floating surfaces; no platform Spinner or AlertDialog chrome. */
final class UiMenus {
    static final int TEXT=0xffeff5f8, MUTED=0xffaab8ca, ACCENT=0xff60e7be;
    static final int SURFACE=0xeb293545, BORDER=0xff435365, FIELD=0xff263445;
    static final int FILL_SELECTED=0x2560e7be;
    static int dp(Context c,float v){return Math.round(UiAppearance.of(c).layout(v)*c.getResources().getDisplayMetrics().density);}
    static int touch(Context c){return Math.round(UiAppearance.of(c).touchDp()*c.getResources().getDisplayMetrics().density);}
    static void font(TextView t,float size,boolean bold){UiAppearance a=UiAppearance.of(t.getContext());t.setTextSize(a.text(size));t.setTypeface(a.typeface(bold));t.setIncludeFontPadding(false);}
    static int color(Context c,int old){
        UiAppearance a=UiAppearance.of(c);
        switch(old){
            case TEXT:return a.fg;case MUTED:return a.muted;case ACCENT:return a.accent;
            case FIELD:return a.field;case BORDER:return a.outline();case SURFACE:return a.panel;
            case FILL_SELECTED:return a.selected();case 0xff2a384a:return a.button;case 0xff10151f:return a.bg;
            default:return old;
        }
    }
    static GradientDrawable shape(Context c,int fill,int radius,int border){
        GradientDrawable d=new GradientDrawable();d.setColor(color(c,fill));d.setCornerRadius(dp(c,UiAppearance.of(c).corner(radius)));
        int line=color(c,border);if(line!=0)d.setStroke(Math.max(1,dp(c,1)),line);return d;
    }
    static RippleDrawable ripple(Context c,int fill,int radius,int border){
        return new RippleDrawable(ColorStateList.valueOf((UiAppearance.of(c).accent&0xffffff)|0x24000000),shape(c,fill,radius,border),shape(c,0xffffffff,radius,0));
    }
    static TextView text(Context c,String value,float size,int color){
        TextView t=new TextView(c);t.setText(value);t.setTextColor(color(c,color));font(t,size,false);return t;
    }
    static LinearLayout col(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
    static LinearLayout row(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    static final class Option {
        final String title,subtitle,detail;final boolean marked;
        Option(String title){this(title,null,null,false);}
        Option(String title,String subtitle,String detail,boolean marked){this.title=title;this.subtitle=subtitle;this.detail=detail;this.marked=marked;}
    }
    /** Full anchor width; algorithm uses screen-visible bounds only to constrain height. */
    static PopupWindow show(View anchor,List<Option> options,int selected,IntConsumer onSelect,Runnable onDismiss){
        if(!anchor.isAttachedToWindow()||anchor.getWidth()<=0||options.isEmpty())return null;
        final Context c=anchor.getContext();
        final PopupWindow pop=new PopupWindow(c);
        LinearLayout shell=col(c);
        shell.setPadding(dp(c,6),dp(c,6),dp(c,6),dp(c,6));
        shell.setBackground(shape(c,UiAppearance.of(c).popup(),16,UiAppearance.of(c).outline()));
        shell.setClipToOutline(true);
        ScrollView scroll=new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);scroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);scroll.setFillViewport(false);
        LinearLayout contents=col(c);scroll.addView(contents,new ScrollView.LayoutParams(-1,-2));
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
        for(int i=0;i<options.size();i++){
            Option o=options.get(i);boolean active=i==selected;
            LinearLayout option=row(c);
            option.setMinimumHeight(Math.max(touch(c),dp(c,o.subtitle==null?48:60)));option.setPadding(dp(c,10),dp(c,6),dp(c,10),dp(c,6));
            option.setBackground(ripple(c,active?FILL_SELECTED:Color.TRANSPARENT,12,0));option.setSelected(active);
            LinearLayout labels=col(c);
            TextView title=text(c,o.title,15,TEXT);title.setMaxLines(3);title.setEllipsize(TextUtils.TruncateAt.END);
            if(active)font(title,15,true);
            labels.addView(title,new LinearLayout.LayoutParams(-1,-2));
            if(o.subtitle!=null){TextView sub=text(c,o.subtitle,12,MUTED);sub.setMaxLines(2);sub.setEllipsize(TextUtils.TruncateAt.END);labels.addView(sub,new LinearLayout.LayoutParams(-1,-2));}
            option.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            String detail=active?"✓":(o.marked?"✓":o.detail);
            if(detail!=null){TextView tail=text(c,detail,active||o.marked?17:12,active||o.marked?ACCENT:MUTED);tail.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);tail.setPadding(dp(c,8),0,0,0);option.addView(tail,new LinearLayout.LayoutParams(-2,-2));}
            if(o.marked&&!active&&o.detail!=null){option.setContentDescription(o.title+", "+o.subtitle+", "+o.detail+", установлена");}
            final int index=i;
            option.setClickable(true);option.setFocusable(true);
            option.setOnClickListener(v->{pop.dismiss();onSelect.accept(index);});
            contents.addView(option,new LinearLayout.LayoutParams(-1,-2));
        }
        int width=anchor.getWidth();
        Rect visible=new Rect();anchor.getWindowVisibleDisplayFrame(visible);
        int[] loc=new int[2];anchor.getLocationOnScreen(loc);
        int gap=dp(c,6);
        int below=visible.bottom-loc[1]-anchor.getHeight()-gap;
        int above=loc[1]-visible.top-gap;
        int limit=MenuGeometry.limitHeight(dp(c,360),below,above,dp(c,240));
        shell.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(limit,View.MeasureSpec.AT_MOST));
        int height=MenuGeometry.popupHeight(shell.getMeasuredHeight(),limit);
        pop.setContentView(shell);pop.setWidth(width);pop.setHeight(height);
        pop.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));pop.setElevation(dp(c,10));
        pop.setFocusable(true);pop.setOutsideTouchable(true);pop.setTouchable(true);pop.setClippingEnabled(true);
        pop.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);pop.setOverlapAnchor(false);
        int animation=c.getResources().getIdentifier("StemPopupAnimation","style",c.getPackageName());if(animation!=0&&UiAppearance.of(c).animations)pop.setAnimationStyle(animation);else pop.setAnimationStyle(0);
        if(Build.VERSION.SDK_INT>=29){pop.setIsClippedToScreen(true);}
        pop.setOnDismissListener(()->{if(onDismiss!=null)onDismiss.run();});
        pop.showAsDropDown(anchor,0,MenuGeometry.anchoredOffset(below,height,gap,anchor.getHeight()),Gravity.START);
        if(selected>=0&&selected<options.size()&&height<contents.getMeasuredHeight()+dp(c,12)){
            scroll.post(()->{View chosen=contents.getChildAt(selected);if(chosen!=null)scroll.scrollTo(0,Math.max(0,chosen.getTop()-dp(c,6)));});
        }
        return pop;
    }
    static TextView action(Context c,String value,boolean primary,boolean danger){
        TextView t=text(c,value,15,primary?UiAppearance.of(c).onAccent:danger?UiAppearance.of(c).danger():TEXT);
        if(primary)t.setTextColor(UiAppearance.of(c).onAccent);t.setGravity(Gravity.CENTER);font(t,14,true);t.setMinHeight(touch(c));
        t.setPadding(dp(c,10),dp(c,5),dp(c,10),dp(c,5));
        t.setBackground(ripple(c,primary?ACCENT:0xff2a384a,12,0));t.setClickable(true);t.setFocusable(true);return t;
    }
    /** Confirmation uses the same translucent slate surface, not a black system dialog. */
    static void confirm(Activity activity,String title,String message,String positive,boolean danger,Runnable onPositive,String extra,Runnable onExtra){
        if(activity.isFinishing()||activity.isDestroyed())return;
        Dialog dialog=new Dialog(activity);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Context c=activity;
        LinearLayout surface=col(c);surface.setPadding(dp(c,22),dp(c,20),dp(c,22),dp(c,20));surface.setBackground(shape(c,SURFACE,24,BORDER));surface.setClipToOutline(true);
        TextView heading=text(c,title,21,TEXT);font(heading,21,true);surface.addView(heading,new LinearLayout.LayoutParams(-1,-2));
        TextView body=text(c,message,14,MUTED);body.setLineSpacing(dp(c,2),1f);LinearLayout.LayoutParams bodyLp=new LinearLayout.LayoutParams(-1,-2);bodyLp.topMargin=dp(c,10);bodyLp.bottomMargin=dp(c,18);surface.addView(body,bodyLp);
        LinearLayout actions=row(c);
        TextView cancel=action(c,"Отмена",false,false),accept=action(c,positive,!danger,danger);
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-2,1);left.rightMargin=dp(c,8);
        actions.addView(cancel,left);actions.addView(accept,new LinearLayout.LayoutParams(0,-2,1));surface.addView(actions,new LinearLayout.LayoutParams(-1,-2));
        cancel.setOnClickListener(v->dialog.dismiss());accept.setOnClickListener(v->{dialog.dismiss();onPositive.run();});
        if(extra!=null&&onExtra!=null){
            TextView link=action(c,extra,false,false);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(c,8);surface.addView(link,lp);
            link.setTextColor(UiAppearance.of(c).accent);link.setOnClickListener(v->{dialog.dismiss();onExtra.run();});
        }
        ScrollView scroll=new ScrollView(c);scroll.setFillViewport(false);scroll.addView(surface,new ScrollView.LayoutParams(-1,-2));dialog.setContentView(scroll);
        dialog.setCanceledOnTouchOutside(true);
        Window w=dialog.getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.22f);int animation=c.getResources().getIdentifier("StemPopupAnimation","style",c.getPackageName());if(animation!=0&&UiAppearance.of(c).animations)w.setWindowAnimations(animation);else w.setWindowAnimations(0);}
        dialog.show();
        if(w!=null){Rect frame=new Rect();activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(frame);int width=Math.max(1,Math.min(dp(c,440),frame.width()-dp(c,24)));int available=Math.max(1,frame.height()-dp(c,32));scroll.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(available,View.MeasureSpec.AT_MOST));w.setLayout(width,Math.min(available,scroll.getMeasuredHeight()));w.setGravity(Gravity.CENTER);}
    }
}
