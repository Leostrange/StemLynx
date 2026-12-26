package io.leostrange.uvr;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.Debug;
import android.os.SystemClock;
import java.io.*;
import java.util.*;
/** Local bounded diagnostic trace, without filenames, paths, audio content or identifiers. */
final class RunDiagnostics {
    private static final Object LOCK=new Object();
    private static final int LIMIT=48*1024;
    private final Context context;private final long started;
    private long last;
    RunDiagnostics(Context c,String engine,int threads,String quality){
        context=c.getApplicationContext();started=SystemClock.elapsedRealtime();
        synchronized(LOCK){try(FileWriter w=new FileWriter(file(context),false)){
            android.content.pm.PackageInfo p=context.getPackageManager().getPackageInfo(context.getPackageName(),0);
            w.write("StemLynx "+p.versionName+" ("+(Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode)+")\nAndroid "+Build.VERSION.SDK_INT+" · "+Build.SUPPORTED_ABIS[0]+" · CPU "+Runtime.getRuntime().availableProcessors()+"\n");
            w.write("engine="+engine+" threads="+threads+" quality="+quality+"\n");
        }catch(Exception ignored){}}
        event("start",true);
    }
    static ActivityManager.MemoryInfo memory(Context c){ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();c.getSystemService(ActivityManager.class).getMemoryInfo(m);return m;}
    static String memoryText(Context c){ActivityManager.MemoryInfo m=memory(c);return String.format(Locale.ROOT,"%.1f / %.1f ГиБ доступно",m.availMem/1073741824d,m.totalMem/1073741824d);}
    static File file(Context c){return new File(c.getFilesDir(),"last-processing.log");}
    void event(String event,boolean force){
        long now=SystemClock.elapsedRealtime();if(!force&&now-last<1500)return;last=now;
        ActivityManager.MemoryInfo mem=memory(context);long available=mem.availMem/(1024*1024),pss=Debug.getPss()/1024;
        String line=String.format(Locale.ROOT,"+%.1fs %s · available=%d MiB · pss=%d MiB\n",(now-started)/1000d,event,available,pss);
        synchronized(LOCK){try{File f=file(context);if(f.length()+line.length()*3>LIMIT&&!force)return;try(FileWriter w=new FileWriter(f,true)){w.write(line);}}catch(IOException ignored){}}
    }
    static String read(Context c){
        synchronized(LOCK){try(BufferedReader r=new BufferedReader(new FileReader(file(c)))){StringBuilder s=new StringBuilder();String line;while((line=r.readLine())!=null&&s.length()<LIMIT){s.append(line).append('\n');}return s.toString();}catch(IOException e){return "";}}
    }
}
