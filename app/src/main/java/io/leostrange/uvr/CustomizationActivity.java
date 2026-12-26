package io.leostrange.uvr;

import android.os.Bundle;
import android.widget.*;
import android.content.res.ColorStateList;

/** Preferences are applied to the preview immediately, and to returning screens on resume. */
public final class CustomizationActivity extends BaseUiActivity {
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout root=root();header(root,"Кастомизация","‹ Назад",this::finish);
        LinearLayout preview=card(root);preview.addView(label("Предпросмотр",18,fg,true));
        preview.addView(label("StemLynx · Микшер",16,accent,true));
        preview.addView(label("Цвета, текст и плотность меняются во всём приложении.",13,muted,false));
        LinearLayout actions=row();Button sample=button("Действие",true);sample.setClickable(false);Button secondary=button("Настройки",false);secondary.setClickable(false);
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-2,1);left.rightMargin=dp(8);actions.addView(sample,left);actions.addView(secondary,new LinearLayout.LayoutParams(0,-2,1));gapBefore(preview,actions);
        spacer(root,12);
        LinearLayout theme=card(root);theme.addView(label("Оформление",18,fg,true));
        option(theme,"Тема","theme",UiAppearance.THEMES,appearance.theme);
        option(theme,"Стиль","style",UiAppearance.STYLES,appearance.style);
        option(theme,"Акцентный цвет","accent",UiAppearance.ACCENTS,appearance.accentChoice);
        option(theme,"Скругление","roundness",UiAppearance.CORNERS,appearance.roundness);
        option(theme,"Прозрачность меню","transparency",UiAppearance.TRANSPARENCIES,appearance.transparency);
        spacer(root,12);
        LinearLayout metrics=card(root);metrics.addView(label("Размеры и шрифты",18,fg,true));
        option(metrics,"Шрифт","font",UiAppearance.FONTS,appearance.font);
        option(metrics,"Размер текста","textScale",UiAppearance.TEXT_SCALES,appearance.textScale);
        option(metrics,"Масштаб интерфейса","scale",UiAppearance.SCALES,appearance.scale);
        option(metrics,"Плотность элементов","density",UiAppearance.DENSITIES,appearance.density);
        metrics.addView(label("Области нажатия остаются не меньше 48 dp. Размеры учитывают системный масштаб текста.",12,muted,false));
        Switch animate=new Switch(this);animate.setText("Анимации меню");animate.setTextColor(fg);UiMenus.font(animate,14,false);animate.setMinHeight(touch());animate.setChecked(appearance.animations);animate.setThumbTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{accent,muted}));gapBefore(metrics,animate);
        animate.setOnCheckedChangeListener((v,checked)->{UiAppearance.prefs(this).edit().putBoolean("animations",checked).apply();recreate();});
        Button reset=button("Сбросить оформление",false);root.addView(reset);reset.setOnClickListener(v->UiMenus.confirm(this,"Сбросить оформление?","Настройки разделения, модели, история и эффекты не изменятся.","Сбросить",false,()->{UiAppearance.prefs(this).edit().clear().apply();recreate();},null,null));
    }
    private void option(LinearLayout card,String title,String key,String[] values,int chosen){
        spacer(card,8);card.addView(label(title,13,muted,false));DropdownField f=new DropdownField(this);f.setItems(values);f.setSelection(chosen);card.addView(f);
        f.setOnSelectionChanged(i->{if(i!=chosen){UiAppearance.prefs(this).edit().putInt(key,i).apply();recreate();}});
    }
}
