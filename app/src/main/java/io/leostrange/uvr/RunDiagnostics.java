package io.leostrange.uvr;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.Debug;
import android.os.SystemClock;
import java.io.*;
import java.util.*;
/** Local bounded diagnostic trace, without filenames, paths, audio content or identifiers. */
final class RunDiagnostics implements AutoCloseable {
    private static final Object LOCK=new Object();
    private static final int LIMIT=48*1024;
    private final Context context;private final long started,cpuStarted;
    private volatile long last;
    private final Thread sampler;
    private long maxPss, minAvailable=Long.MAX_VALUE, sampleCount;
    private volatile boolean closed;
    RunDiagnostics(Context c,String engine,int threads,String quality){
        context=c.getApplicationContext();started=SystemClock.elapsedRealtime();cpuStarted=android.os.Process.getElapsedCpuTime();
        synchronized(LOCK){try(FileWriter w=new FileWriter(file(context),false)){
            android.content.pm.PackageInfo p=context.getPackageManager().getPackageInfo(context.getPackageName(),0);
            w.write("StemLynx "+p.versionName+" ("+(Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode)+")\nAndroid "+Build.VERSION.SDK_INT+" · "+Build.SUPPORTED_ABIS[0]+" · CPU "+Runtime.getRuntime().availableProcessors()+"\n");
            w.write("engine="+engine+" threads="+threads+" quality="+quality+"\n");
            if(Build.VERSION.SDK_INT>=31)w.write("soc="+Build.SOC_MANUFACTURER+" "+Build.SOC_MODEL+"\n");
            try{w.write("onnx_providers="+ai.onnxruntime.OrtEnvironment.getAvailableProviders()+"\n");}catch(Throwable ignored){w.write("onnx_providers=unavailable\n");}

        }catch(Exception ignored){}}
        event("start",true);
        sampler=new Thread(()->{
            int ticks=0;
            while(!closed){
                try{Thread.sleep(2000);if(!closed){if(++ticks%5==0)event("memory_poll",false);else sample();}}
                catch(InterruptedException e){return;}
                catch(RuntimeException ignored){}
            }
        },"stemlynx-memory-monitor");
        sampler.setDaemon(true);sampler.start();
    }
    static ActivityManager.MemoryInfo memory(Context c){ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();c.getSystemService(ActivityManager.class).getMemoryInfo(m);return m;}
    static String memoryText(Context c){ActivityManager.MemoryInfo m=memory(c);return String.format(Locale.ROOT,"%.1f / %.1f ГиБ доступно",m.availMem/1073741824d,m.totalMem/1073741824d);}
    static File file(Context c){return new File(c.getFilesDir(),"last-processing.log");}
    private synchronized long[] sample(){
        ActivityManager.MemoryInfo mem=memory(context);long available=mem.availMem/(1024*1024),pss=Debug.getPss()/1024;
        maxPss=Math.max(maxPss,pss);minAvailable=Math.min(minAvailable,available);sampleCount++;
        return new long[]{available,pss};
    }
    @Override public void close(){
        closed=true;sampler.interrupt();
        boolean interrupted=false;
        while(sampler.isAlive())try{sampler.join();}catch(InterruptedException e){interrupted=true;}
        long[] summary;
        synchronized(this){summary=new long[]{maxPss,minAvailable,sampleCount};}
        event("memory_summary sampled_max_pss="+summary[0]+" MiB sampled_min_available="+summary[1]+" MiB samples="+summary[2],true);
        long wall=Math.max(1,SystemClock.elapsedRealtime()-started),cpu=android.os.Process.getElapsedCpuTime()-cpuStarted;
        event(String.format(Locale.ROOT,"resource_summary wall_ms=%d process_cpu_ms=%d mean_cpu_cores=%.2f free_storage_mib=%d",wall,cpu,cpu/(double)wall,context.getFilesDir().getUsableSpace()/1048576),true);
        if(interrupted)Thread.currentThread().interrupt();
    }
    void event(String event,boolean force){
        long now=SystemClock.elapsedRealtime();if(!force&&now-last<1500)return;last=now;
        long[] memory=sample();long available=memory[0],pss=memory[1];
        Runtime runtime=Runtime.getRuntime();
        String line=String.format(Locale.ROOT,"+%.1fs %s · available=%d MiB · pss=%d MiB · java_used=%d MiB · native_heap=%d MiB\n",(now-started)/1000d,event,available,pss,(runtime.totalMemory()-runtime.freeMemory())/1048576,Debug.getNativeHeapAllocatedSize()/1048576);
        synchronized(LOCK){try{File f=file(context);if(f.length()+line.length()*3>LIMIT-1024&&!force)return;try(FileWriter w=new FileWriter(f,true)){w.write(line);}}catch(IOException ignored){}}
    }
    static String read(Context c){
        synchronized(LOCK){try(BufferedReader r=new BufferedReader(new FileReader(file(c)))){StringBuilder s=new StringBuilder();String line;while((line=r.readLine())!=null&&s.length()<LIMIT){s.append(line).append('\n');}return s.toString();}catch(IOException e){return "";}}
    }
}
