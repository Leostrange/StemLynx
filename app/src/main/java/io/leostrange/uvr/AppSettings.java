package io.leostrange.uvr;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.List;

final class AppSettings {
    static final String[] KIT_IDS={"6b31de20e84392859a3d09d43f089515","c3b29bdce8c4fa17ec609e16220330ab","4910e7827f335048bdac11fa967772f9"};
    static final int[] KIT_ITEMS={6,7,8};
    static final String[] MODES={"2 дорожки · выбранная модель","4 дорожки · Kuielab B","4 дорожки · HTDemucs (эксперимент)","4 дорожки · HTDemucs Lite (эксперимент)"};
    static final String[] DEMUCS_QUALITY={"Быстро · 12,5% перекрытие","Баланс · 25% перекрытие","Максимум · 50% перекрытие"};
    static final String[] BACKENDS={"CPU · стабильный","XNNPACK · эксперимент","Авто · по замерам"};
    static final String[] THREADS={"1","2","4","6","8","Автоматически"};
    static final String[] CLEANUP={"Выключена","Мягкая · 35%","Усиленная · 70%","Адаптивная · защита инструментов"};
    static final String[] QUALITY={"Быстро · 25% перекрытие","Баланс · 50% перекрытие","Максимум · двойной анализ"};
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("MainActivity",Context.MODE_PRIVATE);}
    static int index(SharedPreferences p,String key,int fallback,int count){return Math.max(0,Math.min(count-1,p.getInt(key,fallback)));}
    static int mode(SharedPreferences p){return index(p,"mode",0,MODES.length);}
    static int quality(SharedPreferences p){return index(p,"quality",1,3);}
    static int resource(SharedPreferences p){return index(p,"resourceProfile",0,CpuProfile.RESOURCES.length);}
    static int cleanup(SharedPreferences p){return index(p,"cleanup",0,CLEANUP.length);}
    static int backend(SharedPreferences p){return index(p,"backend",0,BACKENDS.length);}
    static boolean xnnpack(SharedPreferences p){return backend(p)==ComputeTuning.XNNPACK;}
    static int threadIndex(SharedPreferences p){return index(p,"threadIndex",5,THREADS.length);}
    static int requestedThreads(SharedPreferences p){int i=threadIndex(p);return i==5?0:Integer.parseInt(THREADS[i]);}
    static ModelStore.Entry selected(List<ModelStore.Entry> entries,String id){
        for(ModelStore.Entry e:entries)if(e.id.equals(id))return e;return entries.isEmpty()?null:entries.get(0);
    }
    static ModelStore.Entry[] kit(List<ModelStore.Entry> entries){
        ModelStore.Entry[] k=new ModelStore.Entry[3];
        for(int i=0;i<3;i++)for(ModelStore.Entry e:entries)if(e.id.equals(KIT_IDS[i])){k[i]=e;break;}
        return k;
    }
    static boolean kitReady(List<ModelStore.Entry> entries){for(ModelStore.Entry e:kit(entries))if(e==null)return false;return true;}
}
