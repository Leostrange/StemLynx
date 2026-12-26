package io.leostrange.uvr;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

abstract class BaseUiActivity extends Activity {
    UiAppearance appearance;
    int bg,panel,fg,muted,accent;
    private LinearLayout shell;
    private ScrollView scroll;
    private int restoreScroll;
    @Override public void onCreate(Bundle b){
        appearance=UiAppearance.read(this);
        if(appearance.light)setTheme(R.style.AppThemeLight);
        super.onCreate(b);
        bg=appearance.bg;panel=appearance.panel;fg=appearance.fg;muted=appearance.muted;accent=appearance.accent;
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(appearance.light?(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR):0);
        if(b!=null)restoreScroll=b.getInt("ui_scroll",0);
    }
    @Override protected void onResume(){super.onResume();if(!appearance.key().equals(UiAppearance.read(this).key()))recreate();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);if(scroll!=null)out.putInt("ui_scroll",scroll.getScrollY());}
    int dp(float v){return UiMenus.dp(this,v);}
    int touch(){return UiMenus.touch(this);}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    LinearLayout root(){
        shell=column();shell.setBackgroundColor(bg);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
        LinearLayout l=column();l.setFocusableInTouchMode(true);l.setPadding(dp(16),dp(6),dp(16),dp(18));scroll.addView(l,new ScrollView.LayoutParams(-1,-2));shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(shell);l.requestFocus();
        if(restoreScroll>0)scroll.post(()->scroll.scrollTo(0,restoreScroll));return l;
    }
    void header(LinearLayout root,String title,String action,Runnable click){
        LinearLayout r=row();r.setPadding(dp(16),dp(8),dp(16),dp(8));r.setBackgroundColor(bg);
        TextView t=label(title,25,fg,true);r.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        TextView a=UiMenus.action(this,action,false,false);UiMenus.font(a,13,true);a.setMinHeight(touch());a.setPadding(dp(10),dp(4),dp(10),dp(4));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.leftMargin=dp(8);r.addView(a,p);a.setOnClickListener(v->click.run());
        shell.addView(r,0,new LinearLayout.LayoutParams(-1,-2));
    }
    LinearLayout card(LinearLayout parent){
        LinearLayout l=column();l.setBackground(UiMenus.shape(this,panel,16,0));l.setPadding(dp(12),dp(12),dp(12),dp(12));parent.addView(l,new LinearLayout.LayoutParams(-1,-2));return l;
    }
    void spacer(LinearLayout parent,int h){parent.addView(new View(this),new LinearLayout.LayoutParams(1,dp(Math.min(h,14))));}
    void gapBefore(LinearLayout parent,View child){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);parent.addView(child,lp);}
    TextView label(String s,int size,int color,boolean bold){
        TextView t=UiMenus.text(this,s,size,color);UiMenus.font(t,size,bold);t.setPadding(0,dp(2),0,dp(3));return t;
    }
    Button button(String text,boolean primary){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);UiMenus.font(b,14,false);b.setTextColor(primary?appearance.onAccent:fg);
        b.setBackground(UiMenus.ripple(this,primary?accent:appearance.button,12,0));b.setMinHeight(touch());b.setMinimumHeight(touch());b.setPadding(dp(10),dp(5),dp(10),dp(5));b.setElevation(0);b.setStateListAnimator(null);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);b.setLayoutParams(lp);return b;
    }
    void editField(EditText e){UiMenus.font(e,14,false);e.setTextColor(fg);e.setHintTextColor(muted);e.setBackground(UiMenus.shape(this,appearance.field,12,appearance.outline()));e.setPadding(dp(12),dp(8),dp(12),dp(8));e.setMinHeight(touch());}
    void enabled(View v,boolean yes){v.setEnabled(yes);v.setAlpha(yes?1f:.46f);}
}
