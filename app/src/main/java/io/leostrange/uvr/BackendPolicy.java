package io.leostrange.uvr;

import ai.onnxruntime.OrtException;
import java.io.InterruptedIOException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Experimental execution provider with one whole-job CPU retry. No retry on I/O or OOM. */
final class BackendPolicy {
    interface Attempt {void run(boolean xnnpack)throws Exception;}
    static boolean useXnnpack(boolean requested,boolean demucs,boolean available){
        return requested&&!demucs&&available;
    }
    static boolean run(boolean xnnpack,AtomicBoolean stop,Attempt attempt,Runnable fallback)throws Exception{
        check(stop);
        try{attempt.run(xnnpack);return xnnpack;}
        catch(OrtException|LinkageError failure){
            if(!xnnpack)throw failure;
            check(stop);
            fallback.run();
            check(stop);
            attempt.run(false);return false;
        }
    }
    private static void check(AtomicBoolean stop)throws InterruptedIOException{
        if(stop.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Отменено");
    }
}
