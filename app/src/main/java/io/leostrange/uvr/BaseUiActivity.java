package io.leostrange.uvr;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

abstract class BaseUiActivity extends Activity {
    final int bg=0xff10151f,panel=0xff1a2331,fg=0xffeff5f8,muted=0xffaab8ca,accent=0xff60e7be;
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);}
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    LinearLayout root(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(bg);scroll.setVerticalScrollBarEnabled(false);
        LinearLayout l=column();l.setPadding(dp(20),dp(20),dp(20),dp(24));scroll.addView(l,new ScrollView.LayoutParams(-1,-2));setContentView(scroll);return l;
    }
    void header(LinearLayout root,String title,String action,Runnable click){
        LinearLayout r=row();TextView t=label(title,29,fg,true);r.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        TextView a=UiMenus.action(this,action,false,false);a.setTextSize(13);a.setMinHeight(dp(44));a.setPadding(dp(12),dp(6),dp(12),dp(6));r.addView(a,new LinearLayout.LayoutParams(-2,-2));
        a.setOnClickListener(v->click.run());root.addView(r,new LinearLayout.LayoutParams(-1,-2));spacer(root,20);
    }
    LinearLayout card(LinearLayout parent){
        LinearLayout l=column();l.setBackground(UiMenus.shape(this,panel,18,0));l.setPadding(dp(16),dp(16),dp(16),dp(16));parent.addView(l,new LinearLayout.LayoutParams(-1,-2));return l;
    }
    void spacer(LinearLayout parent,int h){parent.addView(new View(this),new LinearLayout.LayoutParams(1,dp(h)));}
    TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setPadding(0,dp(3),0,dp(4));return t;
    }
    Button button(String text,boolean primary){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(primary?bg:fg);
        b.setBackground(UiMenus.ripple(this,primary?accent:0xff2a384a,12,0));b.setMinHeight(dp(48));b.setPadding(dp(10),dp(6),dp(10),dp(6));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(10);b.setLayoutParams(lp);return b;
    }
    void enabled(View v,boolean yes){v.setEnabled(yes);v.setAlpha(yes?1f:.46f);}
}
