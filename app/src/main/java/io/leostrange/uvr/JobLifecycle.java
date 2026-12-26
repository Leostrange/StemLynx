package io.leostrange.uvr;

/** Explicit job states, independent of any Activity. */
final class JobLifecycle {
    static final String IDLE="idle",QUEUED="queued",RUNNING="running",DONE="done",FAILED="failed",CANCELLED="cancelled",INTERRUPTED="interrupted";
    static boolean retryable(String state){return FAILED.equals(state)||INTERRUPTED.equals(state);}
    static boolean active(String state){return QUEUED.equals(state)||RUNNING.equals(state);}
    static boolean canFinish(String state,String job,String current){return active(state)&&job!=null&&job.equals(current);}
    static boolean orphaned(String state,String job,String activeId,long ageMs){
        if(!active(state)||job==null||job.equals(activeId))return false;
        return RUNNING.equals(state)||ageMs>20000;
    }
    static boolean canRecoverSingle(String state,boolean batch,boolean committed){
        return !batch&&committed&&(active(state)||retryable(state)||DONE.equals(state));
    }
    static boolean canRecoverBatch(String state,int checkpoint,int total){
        return total>=2&&checkpoint==total&&(active(state)||retryable(state));
    }
}
