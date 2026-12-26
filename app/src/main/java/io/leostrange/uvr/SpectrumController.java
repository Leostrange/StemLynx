package io.leostrange.uvr;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Rect;
import android.os.*;
import android.view.View;
import java.util.concurrent.*;

/** Main-thread visibility/scheduling plus one bounded background FFT; never runs on audio thread. */
final class SpectrumController {
    private final Context context;private final String job;private final SpectrumView view;
    private final MixerState state=MixerState.INSTANCE;private final SpectrumMonitor monitor=SpectrumMonitor.INSTANCE;
    private final Object owner=new Object();private final Rect visible=new Rect();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private ExecutorService worker;private SpectrumAnalyzer analyzer;private short[] pcm;private float[] db;
    private boolean resumed,expanded,active,busy,closed,slow,constrained;
    private long generation,lastSerial=-1,lastEpoch=-1,lastCheck;
    SpectrumController(Context context,String job,SpectrumView view){this.context=context;this.job=job;this.view=view;}
    void expanded(boolean expanded){this.expanded=expanded;schedule();}
    void resumed(boolean resumed){this.resumed=resumed;schedule();}
    private void schedule(){handler.removeCallbacks(tick);if(resumed&&expanded&&!closed)handler.post(tick);else deactivate();}
    private void deactivate(){
        if(active){monitor.disable(owner);active=false;generation++;lastSerial=-1;lastEpoch=-1;}view.clear();
    }
    private final Runnable tick=new Runnable(){public void run(){
        if(closed||!resumed||!expanded)return;
        MixerState.PlaybackSnapshot s=state.playbackSnapshot();
        if(!job.equals(s.id)||!s.playing||!view.isShown()||!view.getGlobalVisibleRect(visible)||visible.height()<view.getHeight()/3){
            deactivate();handler.postDelayed(this,250);return;
        }
        if(!active){monitor.enable(owner,job);active=true;lastSerial=-1;}
        if(lastEpoch!=s.revision){lastEpoch=s.revision;lastSerial=-1;generation++;view.clear();}
        long now=SystemClock.elapsedRealtime();
        if(now-lastCheck>=3000||lastCheck==0){
            lastCheck=now;ActivityManager am=(ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);PowerManager pm=(PowerManager)context.getSystemService(Context.POWER_SERVICE);
            ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();if(am!=null)am.getMemoryInfo(info);
            constrained=(am!=null&&(am.isLowRamDevice()||info.lowMemory||info.availMem<1024L*1024*1024))||(pm!=null&&pm.isPowerSaveMode());
        }
        if(!busy){
            if(pcm==null){pcm=new short[SpectrumMonitor.SAMPLES];db=new float[SpectrumAnalyzer.BANDS];}
            long serial=monitor.copy(owner,job,s.revision,lastSerial,pcm);
            if(serial>=0){
                lastSerial=serial;busy=true;long ticket=generation,epoch=s.revision;
                if(worker==null)worker=Executors.newSingleThreadExecutor();
                worker.execute(()->{
                    long start=System.nanoTime();boolean ok=false;
                    try{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);if(analyzer==null)analyzer=new SpectrumAnalyzer();analyzer.analyze(pcm,db);ok=true;}catch(RuntimeException ignored){}
                    long elapsed=System.nanoTime()-start;boolean success=ok;
                    handler.post(()->{busy=false;slow=elapsed>20_000_000L;if(closed||!active||ticket!=generation||!success)return;MixerState.PlaybackSnapshot live=state.playbackSnapshot();if(live.playing&&job.equals(live.id)&&live.revision==epoch)view.show(db);});
                });
            }
        }
        handler.postDelayed(this,constrained||slow?167:83);
    }};
    void close(){closed=true;handler.removeCallbacks(tick);deactivate();if(worker!=null)worker.shutdownNow();}
}
