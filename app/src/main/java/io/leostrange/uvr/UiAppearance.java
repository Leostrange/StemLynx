package io.leostrange.uvr;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;

/** Independent UI preferences; never changes separation or mixer DSP settings. */
final class UiAppearance {
    static final String[] THEMES={"Системная","Графит","Светлая","AMOLED","Полночь","Лес","Песочная"};
    static final String[] STYLES={"Минималистичный","Классический","Мягкий"};
    static final String[] FONTS={"Системный","Без засечек","Сжатый","С засечками","Моноширинный"};
    static final String[] DENSITIES={"Компактная","Стандартная","Свободная"};
    static final String[] SCALES={"85%","95%","100%","110%","120%"};
    static final String[] TEXT_SCALES={"85%","95%","100%","110%","120%","135%"};
    static final String[] ACCENTS={"Мятный","Голубой","Лавандовый","Янтарный","Розовый"};
    static final String[] CORNERS={"По стилю","Небольшое","Среднее","Сильное"};
    static final String[] TRANSPARENCIES={"4%","6%","8%","10%","12%"};
    private static final float[] SCALE={.85f,.95f,1f,1.10f,1.20f,1.35f};
    private static final int[][] PALETTES={
        {0xff10151f,0xff1a2331,0xff263445,0xff2a384a,0xffeff5f8,0xffaab8ca,0xff435365},
        {0xfff1f3f6,0xffffffff,0xffe7edf3,0xffe2e8ef,0xff202b38,0xff526175,0xffbdc8d6},
        {0xff000000,0xff11151b,0xff1c2530,0xff222c37,0xfff5f7fa,0xffa8b5c3,0xff394651},
        {0xff10142a,0xff1b2342,0xff283355,0xff303d61,0xfff2f3ff,0xffb0b9dc,0xff4c5a80},
        {0xff101d1a,0xff192a25,0xff243b33,0xff2c453b,0xffedf7f0,0xffadc5b8,0xff405d50},
        {0xfff5efe5,0xfffffbf4,0xffeee4d5,0xffe9ddcc,0xff382e24,0xff695a4c,0xffc7b9a6}
    };
    private static final int[] DARK_ACCENTS={0xff60e7be,0xff80c8ff,0xffbba9ff,0xffffbc79,0xffff9bbd};
    private static final int[] LIGHT_ACCENTS={0xff08775e,0xff175d9c,0xff6647a5,0xffa15307,0xffa63b66};
    final int theme,style,font,density,scale,textScale,accentChoice,transparency,roundness;
    final boolean animations,light;
    final int bg,panel,field,button,fg,muted,border,accent,onAccent;
    UiAppearance(int theme,int style,int font,int density,int scale,int textScale,int accentChoice,int transparency,int roundness,boolean animations,boolean systemDark){
        this.theme=clamp(theme,THEMES.length,1);this.style=clamp(style,STYLES.length,0);this.font=clamp(font,FONTS.length,0);
        this.density=clamp(density,DENSITIES.length,0);this.scale=clamp(scale,SCALES.length,2);this.textScale=clamp(textScale,TEXT_SCALES.length,2);
        this.accentChoice=clamp(accentChoice,ACCENTS.length,0);this.transparency=clamp(transparency,TRANSPARENCIES.length,0);this.roundness=clamp(roundness,CORNERS.length,0);this.animations=animations;
        int idx=this.theme==0?(systemDark?0:1):this.theme-1;light=idx==1||idx==5;
        int[] p=PALETTES[idx];bg=p[0];panel=p[1];field=p[2];button=p[3];fg=p[4];muted=p[5];border=p[6];
        accent=(light?LIGHT_ACCENTS:DARK_ACCENTS)[this.accentChoice];onAccent=light?0xffffffff:0xff10151f;
    }
    static int clamp(int i,int n,int fallback){return i>=0&&i<n?i:fallback;}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("appearance_v1",Context.MODE_PRIVATE);}
    static UiAppearance read(Context c){
        SharedPreferences p=prefs(c);boolean dark=(c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        return new UiAppearance(p.getInt("theme",1),p.getInt("style",0),p.getInt("font",0),p.getInt("density",0),p.getInt("scale",2),p.getInt("textScale",2),p.getInt("accent",0),p.getInt("transparency",0),p.getInt("roundness",0),p.getBoolean("animations",true),dark);
    }
    static UiAppearance of(Context c){return c instanceof BaseUiActivity&&((BaseUiActivity)c).appearance!=null?((BaseUiActivity)c).appearance:read(c);}
    float layout(float value){return value*SCALE[scale]*(density==0?.90f:density==2?1.12f:1f);}
    float text(float value){return value*SCALE[textScale];}
    int corner(int radius){return Math.max(4,Math.round(radius*(roundness==1?.55f:roundness==2?1f:roundness==3?1.5f:style==0?.73f:style==2?1.35f:1f)));}
    int touchDp(){return Math.max(48,Math.round(layout(48)));}
    int popup(){return ((255-Math.round(255*(4+2*transparency)/100f))<<24)|(field&0xffffff);}
    int selected(){return blend(field,accent,light?.12f:.20f);}
    int outline(){return style==1?border:0;}
    int warning(){return light?0xff8a4c04:0xffffc981;}
    int danger(){return light?0xffac313b:0xffffa7a7;}
    static int blend(int base,int over,float f){int r=Math.round(((base>>16)&255)*(1-f)+((over>>16)&255)*f),g=Math.round(((base>>8)&255)*(1-f)+((over>>8)&255)*f),b=Math.round((base&255)*(1-f)+(over&255)*f);return 0xff000000|(r<<16)|(g<<8)|b;}
    Typeface typeface(boolean bold){
        if(font==0)return bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT;
        String[] names={"sans-serif","sans-serif","sans-serif-condensed","serif","monospace"};
        return Typeface.create(names[font],bold?Typeface.BOLD:Typeface.NORMAL);
    }
    String key(){return theme+":"+style+":"+font+":"+density+":"+scale+":"+textScale+":"+accentChoice+":"+transparency+":"+roundness+":"+animations+":"+light;}
}
