package io.leostrange.uvr;

import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import java.util.concurrent.atomic.AtomicBoolean;

/** Keep RunOptions alive until the cancellation watcher has exited. */
final class InferenceCancellation implements AutoCloseable {
    private final Thread watcher;private volatile boolean done;
    InferenceCancellation(OrtSession.RunOptions opts,AtomicBoolean stop){
        Thread owner=Thread.currentThread();
        watcher=new Thread(()->{
            try{
                while(!done){
                    if(stop.get()||owner.isInterrupted()){opts.setTerminate(true);return;}
                    Thread.sleep(100);
                }
            }catch(InterruptedException|OrtException ignored){}
        },"stemlynx-inference-cancel");
        watcher.setDaemon(true);watcher.start();
    }
    public void close(){
        done=true;watcher.interrupt();boolean interrupted=false;
        while(watcher.isAlive())try{watcher.join();}catch(InterruptedException e){interrupted=true;}
        if(interrupted)Thread.currentThread().interrupt();
    }
}
