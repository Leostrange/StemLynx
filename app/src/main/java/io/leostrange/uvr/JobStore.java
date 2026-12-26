package io.leostrange.uvr;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.util.*;

/** The current task and last completed result survive Activity recreation/process restart. */
final class JobStore {
    private static final Object LOCK=new Object();
    final Context ctx;
    final SharedPreferences prefs;
    JobStore(Context c){ctx=c.getApplicationContext();prefs=ctx.getSharedPreferences("separation_job",Context.MODE_PRIVATE);}
    static final class State {
        final String id,status,message,source;final int progress;final long updated;
        State(String id,String status,String message,String source,int progress,long updated){this.id=id;this.status=status;this.message=message;this.source=source;this.progress=progress;this.updated=updated;}
        boolean busy(){return JobLifecycle.active(status);}
    }
    State state(){synchronized(LOCK){return new State(prefs.getString("id",null),prefs.getString("state",JobLifecycle.IDLE),prefs.getString("message",""),prefs.getString("source",""),prefs.getInt("progress",0),prefs.getLong("updated",0));}}
    RecoveryPlan recovery(){synchronized(LOCK){return RecoveryPlan.decode(prefs.getString("recovery",null));}}
    int checkpoint(){synchronized(LOCK){return prefs.getInt("checkpoint",0);}}
    boolean hasRetry(){synchronized(LOCK){return JobLifecycle.retryable(state().status)&&prefs.contains("recovery");}}
    String begin(RecoveryPlan plan){
        synchronized(LOCK){
            if(plan==null||state().busy()||prefs.contains("recovery")||MixExportState.INSTANCE.snapshot().busy||SeparationService.activeId!=null)return null;
            String id=UUID.randomUUID().toString();
            boolean ok=queued(id,plan.source,0).putString("recovery",plan.encode()).putInt("checkpoint",0).commit();
            return ok?id:null;
        }
    }
    private SharedPreferences.Editor queued(String id,String source,int progress){
        return prefs.edit().putString("id",id).putString("state",JobLifecycle.QUEUED).putString("source",source).putString("message","Подготовка…").putInt("progress",progress).putLong("updated",System.currentTimeMillis());
    }
    String retry(){
        synchronized(LOCK){
            RecoveryPlan plan=recovery();State s=state();int completed=checkpoint();
            if(plan==null||!JobLifecycle.retryable(s.status)||completed<0||completed>plan.total()||SeparationService.activeId!=null||MixExportState.INSTANCE.snapshot().busy)return null;
            String id=UUID.randomUUID().toString();return queued(id,plan.source,completed*100/plan.total()).commit()?id:null;
        }
    }
    boolean checkpoint(String id,int next){
        synchronized(LOCK){
            State s=state();RecoveryPlan p=recovery();if(!id.equals(s.id)||!s.busy()||p==null||!p.batch())return false;
            try{return prefs.edit().putInt("checkpoint",RecoveryPlan.checkpoint(checkpoint(),next,p.total())).commit();}catch(IllegalArgumentException ex){return false;}
        }
    }
    void cleanupRecovery(String id){
        synchronized(LOCK){
            State s=state();if(id==null||!id.equals(s.id)||s.busy()||JobLifecycle.retryable(s.status))return;
            RecoveryRequest.release(ctx,recovery());prefs.edit().remove("recovery").remove("checkpoint").commit();
        }
    }
    boolean discardRecovery(){
        synchronized(LOCK){
            State s=state();if(!JobLifecycle.retryable(s.status)||SeparationService.activeId!=null||MixExportState.INSTANCE.snapshot().busy)return false;
            RecoveryRequest.release(ctx,recovery());
            return prefs.edit().remove("recovery").remove("checkpoint").putString("state",JobLifecycle.CANCELLED).putString("message","Незавершённая задача удалена").putLong("updated",System.currentTimeMillis()).commit();
        }
    }
    boolean start(String id){synchronized(LOCK){State s=state();if(!id.equals(s.id)||!JobLifecycle.QUEUED.equals(s.status))return false;return prefs.edit().putString("state",JobLifecycle.RUNNING).putString("message","Декодирование аудио…").putLong("updated",System.currentTimeMillis()).commit();}}
    void update(String id,int p,String text){
        synchronized(LOCK){State s=state();if(!JobLifecycle.canFinish(s.status,id,s.id))return;prefs.edit().putInt("progress",Math.max(0,Math.min(99,p))).putString("message",text).putLong("updated",System.currentTimeMillis()).apply();}
    }
    boolean finish(String id,String status,String text){
        synchronized(LOCK){State s=state();if(!JobLifecycle.canFinish(s.status,id,s.id))return false;return prefs.edit().putString("state",status).putString("message",text).putLong("updated",System.currentTimeMillis()).commit();}
    }
    boolean complete(String id,String source,String[] stems,long frames)throws IOException{
        synchronized(LOCK){
            State s=state();if(!JobLifecycle.canFinish(s.status,id,s.id))return false;
            migrateLegacy();ResultHistory.write(folder(id),source,stems,frames,System.currentTimeMillis());
            return prefs.edit().putString("state",JobLifecycle.DONE).putInt("progress",100).putString("message","Разделение завершено")
                .putString("result_id",id).putString("result_source",source).putString("result_stems",String.join("|",stems))
                .putLong("result_frames",frames).putLong("updated",System.currentTimeMillis()).commit();
        }
    }
    boolean preserveCompleted(String id){
        synchronized(LOCK){
            if(!validId(id))return false;ResultHistory.Entry entry=ResultHistory.read(folder(id));
            return entry!=null&&entry.complete;
        }
    }
    boolean recoverCompleted(String id){
        synchronized(LOCK){
            State s=state();if(!validId(id)||!id.equals(s.id))return false;
            RecoveryPlan plan=recovery();ResultHistory.Entry entry=ResultHistory.read(folder(id));
            if(!JobLifecycle.canRecoverSingle(s.status,plan!=null&&plan.batch(),entry!=null&&entry.complete))return false;
            if(pointer(entry).putString("state",JobLifecycle.DONE).putInt("progress",100).putString("message","Готовый результат восстановлен").putLong("updated",System.currentTimeMillis()).commit()){
                cleanupRecovery(id);return true;
            }
            return false;
        }
    }
    void reconcile(String activeId){
        synchronized(LOCK){
            if(activeId!=null)return;
            State s=state();boolean orphan=JobLifecycle.orphaned(s.status,s.id,activeId,System.currentTimeMillis()-s.updated);
            if(activeId==null&&(orphan||JobLifecycle.retryable(s.status))){
                RecoveryPlan p=recovery();
                if((p==null||!p.batch())&&preserveCompleted(s.id)){
                    // A valid committed result is never deleted if preferences could not be saved.
                    recoverCompleted(s.id);return;
                }
                if(p!=null&&p.batch()&&JobLifecycle.canRecoverBatch(s.status,checkpoint(),p.total())){
                    if(prefs.edit().putString("state",JobLifecycle.DONE).putInt("progress",100).putString("message","Экспорт очереди завершён · "+p.total()+" / "+p.total()+". Последняя запись истории могла не сохраниться.").putLong("updated",System.currentTimeMillis()).commit()){
                        deleteDirectory(s.id);cleanupRecovery(s.id);
                    }
                    return;
                }
            }
            if(orphan){
                RecoveryPlan p=recovery();
                finish(s.id,p==null?JobLifecycle.FAILED:JobLifecycle.INTERRUPTED,p==null?"Обработка была прервана системой. Запустите её заново.":"Обработка прервана. Можно восстановить задачу.");
                deleteDirectory(s.id);
            }
            if(activeId==null&&!state().busy()&&!JobLifecycle.retryable(state().status)&&prefs.contains("recovery"))cleanupRecovery(state().id);
        }
    }
    static boolean validId(String id){return ResultHistory.validId(id);}
    private File root(){return new File(ctx.getFilesDir(),"separations");}
    File folder(String id){if(!validId(id))throw new IllegalArgumentException("Invalid job ID");return new File(root(),id);}
    File ensureFolder(String id)throws IOException{File d=folder(id);if(!d.isDirectory()&&!d.mkdirs())throw new IOException("Не удалось создать каталог результата");return d;}
    void deleteDirectory(String id){
        if(!validId(id))return;File d=folder(id);File[] files=d.listFiles();if(files!=null)for(File f:files)if(f.isFile())f.delete();d.delete();
    }
    private void migrateLegacy()throws IOException{
        Result r=result();if(r!=null&&ResultHistory.read(folder(r.id))==null)
            ResultHistory.write(folder(r.id),r.source,r.stems,r.frames,Math.max(0,folder(r.id).lastModified()));
    }
    List<ResultHistory.Entry> history()throws IOException{
        synchronized(LOCK){migrateLegacy();return ResultHistory.list(root());}
    }
    long historyBytes(){synchronized(LOCK){return ResultHistory.usedBytes(root());}}
    long availableBytes(){return ctx.getFilesDir().getUsableSpace();}
    private boolean historyLocked(){return state().busy()||SeparationService.activeId!=null||MixExportState.INSTANCE.snapshot().busy;}
    private SharedPreferences.Editor pointer(ResultHistory.Entry e){
        SharedPreferences.Editor edit=prefs.edit();
        if(e==null)return edit.remove("result_id").remove("result_source").remove("result_stems").remove("result_frames");
        return edit.putString("result_id",e.id).putString("result_source",e.source).putString("result_stems",String.join("|",e.stems)).putLong("result_frames",e.frames);
    }
    boolean selectHistory(String id){
        synchronized(LOCK){
            if(historyLocked()||!validId(id))return false;
            ResultHistory.Entry e=ResultHistory.read(folder(id));return e!=null&&e.complete&&pointer(e).commit();
        }
    }
    boolean removeHistory(String id){
        synchronized(LOCK){
            if(historyLocked()||!validId(id)||ResultHistory.read(folder(id))==null)return false;
            if(id.equals(prefs.getString("result_id",null))){
                ResultHistory.Entry next=null;
                for(ResultHistory.Entry e:ResultHistory.list(root()))if(!id.equals(e.id)&&e.complete){next=e;break;}
                if(!pointer(next).commit())return false;
            }
            return ResultHistory.delete(folder(id));
        }
    }
    void archiveBatch(String id,Result r)throws IOException{
        synchronized(LOCK){
            if(!id.equals(state().id)||!state().busy()||!id.equals(r.id))throw new IOException("Очередь уже остановлена");
            File dir=folder(id);ResultHistory.write(dir,r.source,r.stems,r.frames,System.currentTimeMillis());
            File archive=folder(UUID.randomUUID().toString());
            if(!dir.renameTo(archive))throw new IOException("Не удалось сохранить дорожки в истории");
        }
    }
    static final class Result{
        final String id,source;final String[] stems;final File[] files;final long frames;
        Result(String id,String source,String[] stems,File[] files,long frames){this.id=id;this.source=source;this.stems=stems;this.files=files;this.frames=frames;}
    }
    Result result(){
        synchronized(LOCK){
            String id=prefs.getString("result_id",null);if(!validId(id))return null;
            String[] stems=prefs.getString("result_stems","").split("\\|");long frames=prefs.getLong("result_frames",0);
            if((stems.length!=2&&stems.length!=4)||!ResultHistory.validFrames(frames))return null;
            File[] files=new File[stems.length];File d=folder(id);
            for(int i=0;i<files.length;i++){files[i]=new File(d,"stem"+i+".wav");if(!Wav.valid(files[i],frames))return null;}
            return new Result(id,prefs.getString("result_source","audio"),stems,files,frames);
        }
    }
}
