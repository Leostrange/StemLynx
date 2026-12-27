package io.leostrange.uvr;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.Debug;
import android.os.SystemClock;
import android.os.PowerManager;
import android.os.BatteryManager;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;
import java.io.*;
import java.util.*;
/** Local bounded diagnostic trace, without filenames, paths, audio content or identifiers. */
final class RunDiagnostics implements AutoCloseable, Separator.FragmentMetrics {
    private static final Object LOCK=new Object();
    private static final int LIMIT=256*1024;
    private static final long HEARTBEAT_MS=ProcessingTiming.HEARTBEAT_MS;
    private final Context context;private final long started,cpuStarted;
    private volatile long last;
    private final BooleanSupplier wakeHeld;
    private final LongConsumer heartbeat;
    private final PowerManager power;
    private volatile long gapCount, sleepMs, delayedMs;
    private volatile boolean timingContaminated;
    private long fragmentWall,fragmentUptime,fragmentCpu,fragmentGapCount;
    private boolean lastFragmentUsable;
    private final Thread sampler;
    private long maxPss, minAvailable=Long.MAX_VALUE, sampleCount;
    private volatile boolean closed;
    RunDiagnostics(Context c,String engine,int threads,String quality){this(c,engine,threads,quality,()->false,gap->{});}
    RunDiagnostics(Context c,String engine,int threads,String quality,BooleanSupplier wakeHeld,LongConsumer heartbeat){
        this.wakeHeld=wakeHeld;this.heartbeat=heartbeat;power=c.getSystemService(PowerManager.class);
        context=c.getApplicationContext();started=SystemClock.elapsedRealtime();cpuStarted=android.os.Process.getElapsedCpuTime();
        synchronized(LOCK){try(FileWriter w=new FileWriter(file(context),false)){
            android.content.pm.PackageInfo p=context.getPackageManager().getPackageInfo(context.getPackageName(),0);
            w.write("StemLynx "+p.versionName+" ("+(Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode)+")\nAndroid "+Build.VERSION.SDK_INT+" · "+Build.SUPPORTED_ABIS[0]+" · CPU "+Runtime.getRuntime().availableProcessors()+"\n");
            w.write("engine="+engine+" threads="+threads+" quality="+quality+"\n");
            if(Build.VERSION.SDK_INT>=31)w.write("soc="+Build.SOC_MANUFACTURER+" "+Build.SOC_MODEL+"\n");
            try{w.write("onnx_providers="+ai.onnxruntime.OrtEnvironment.getAvailableProviders()+"\n");}catch(Throwable ignored){w.write("onnx_providers=unavailable\n");}

        }catch(Exception ignored){}}
        timingContaminated=!power.isInteractive()||power.isPowerSaveMode()||ComputeStore.thermal(context)>=2;
        event("start "+deviceState(),true);
        sampler=new Thread(()->{
            int ticks=0;
            long previousWall=SystemClock.elapsedRealtime(),previousUptime=SystemClock.uptimeMillis();
            while(!closed){
                try{
                    Thread.sleep(HEARTBEAT_MS);if(closed)return;
                    long wall=SystemClock.elapsedRealtime(),uptime=SystemClock.uptimeMillis();
                    long wallDelta=wall-previousWall,uptimeDelta=Math.max(0,uptime-previousUptime);
                    previousWall=wall;previousUptime=uptime;
                    long sleep=ProcessingTiming.sleepMs(wallDelta,uptimeDelta);
                    long delayed=ProcessingTiming.delayedMs(uptimeDelta);
                    if(ProcessingTiming.isGap(wallDelta)){
                        gapCount++;sleepMs+=sleep;delayedMs+=delayed;timingContaminated=true;
                        event("heartbeat_gap wall_ms="+wallDelta+" sleep_ms="+sleep+" scheduling_delay_ms="+delayed+" "+deviceState(),true);
                    }
                    if(!power.isInteractive()||power.isPowerSaveMode()||ComputeStore.thermal(context)>=2)timingContaminated=true;
                    if(++ticks%5==0){event("memory_poll "+deviceState(),false);heartbeat.accept(0);}
                    if(ProcessingTiming.isGap(wallDelta))heartbeat.accept(wallDelta-HEARTBEAT_MS);
                }catch(InterruptedException e){return;}
                catch(RuntimeException ignored){}
            }
        },"stemlynx-memory-monitor");
        sampler.setDaemon(true);sampler.start();
    }
    boolean timingContaminated(){return timingContaminated||!power.isInteractive()||power.isPowerSaveMode()||ComputeStore.thermal(context)>=2;}
    String deviceState(){
        BatteryManager battery=context.getSystemService(BatteryManager.class);
        ActivityManager.RunningAppProcessInfo proc=new ActivityManager.RunningAppProcessInfo();
        ActivityManager.getMyMemoryState(proc);
        ActivityManager am=context.getSystemService(ActivityManager.class);
        boolean restricted=Build.VERSION.SDK_INT>=28&&am!=null&&am.isBackgroundRestricted();
        return "screen="+power.isInteractive()+" wake_held="+wakeHeld.getAsBoolean()
            +" thermal="+ComputeStore.thermal(context)+" power_save="+power.isPowerSaveMode()
            +" charging="+(battery!=null&&battery.isCharging())
            +" battery_exempt="+power.isIgnoringBatteryOptimizations(context.getPackageName())
            +" background_restricted="+(Build.VERSION.SDK_INT>=28?Boolean.toString(restricted):"unknown")
            +" process_importance="+proc.importance;
    }
    @Override public void start(){
        fragmentWall=SystemClock.elapsedRealtime();fragmentUptime=SystemClock.uptimeMillis();
        fragmentCpu=android.os.Process.getElapsedCpuTime();fragmentGapCount=gapCount;
    }
    @Override public void end(long index,long count,long[] phases){
        long wall=Math.max(1,SystemClock.elapsedRealtime()-fragmentWall),uptime=Math.max(0,SystemClock.uptimeMillis()-fragmentUptime);
        long cpu=Math.max(0,android.os.Process.getElapsedCpuTime()-fragmentCpu);
        boolean usable=ProcessingTiming.usableFragment(wall,uptime,cpu,gapCount!=fragmentGapCount);
        if(!usable)timingContaminated=true;
        event(String.format(Locale.ROOT,"mdx_fragment=%d/%d wall_ms=%d uptime_ms=%d process_cpu_ms=%d mean_cpu_cores=%.2f eta_sample=%s phases_read_stft_infer1_infer2_istft_prep_cleanstft_cleaninfer1_cleaninfer2_cleanistft_apply_write_ms=%s %s",
            index,count,wall,uptime,cpu,cpu/(double)wall,usable?"accepted":"excluded",Arrays.toString(phases),deviceState()),true);
        lastFragmentUsable=usable;
    }
    @Override public boolean etaUsable(){return lastFragmentUsable;}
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
        event("heartbeat_summary gaps="+gapCount+" estimated_sleep_ms="+sleepMs+" estimated_scheduling_delay_ms="+delayedMs,true);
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
        synchronized(LOCK){try{File f=file(context);if(f.length()+line.length()*3>LIMIT){
                // Keep the original run header and recent complete lines; never suppress heartbeats.
                byte[] bytes;try(FileInputStream in=new FileInputStream(f)){bytes=new byte[(int)Math.min(f.length(),LIMIT+8192)];int n=0,r;while(n<bytes.length&&(r=in.read(bytes,n,bytes.length-n))>0)n+=r;if(n<bytes.length)bytes=Arrays.copyOf(bytes,n);}
                int head=Math.min(4096,bytes.length);while(head>0&&bytes[head-1]!='\n')head--;
                int tail=Math.max(head,bytes.length-LIMIT/2);while(tail<bytes.length&&bytes[tail++]!='\n'){}
                try(FileOutputStream out=new FileOutputStream(f,false)){out.write(bytes,0,head);out.write("\n[older events omitted]\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));out.write(bytes,tail,bytes.length-tail);}
            }try(FileWriter w=new FileWriter(f,true)){w.write(line);}}catch(IOException ignored){}}
    }
    static String read(Context c){
        synchronized(LOCK){try(BufferedReader r=new BufferedReader(new FileReader(file(c)))){StringBuilder s=new StringBuilder();String line;while((line=r.readLine())!=null&&s.length()<LIMIT){s.append(line).append('\n');}return s.toString();}catch(IOException e){return "";}}
    }
}

