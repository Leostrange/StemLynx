package io.leostrange.uvr;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.util.UUID;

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
    String begin(String source){
        synchronized(LOCK){
            if(state().busy()||MixExportState.INSTANCE.snapshot().busy)return null;
            String id=UUID.randomUUID().toString();
            boolean ok=prefs.edit().putString("id",id).putString("state",JobLifecycle.QUEUED).putString("source",source).putString("message","Подготовка…").putInt("progress",0).putLong("updated",System.currentTimeMillis()).commit();
            return ok?id:null;
        }
    }
    boolean start(String id){synchronized(LOCK){State s=state();if(!id.equals(s.id)||!JobLifecycle.QUEUED.equals(s.status))return false;return prefs.edit().putString("state",JobLifecycle.RUNNING).putString("message","Декодирование аудио…").putLong("updated",System.currentTimeMillis()).commit();}}
    void update(String id,int p,String text){
        synchronized(LOCK){State s=state();if(!JobLifecycle.canFinish(s.status,id,s.id))return;prefs.edit().putInt("progress",Math.max(0,Math.min(99,p))).putString("message",text).putLong("updated",System.currentTimeMillis()).apply();}
    }
    boolean finish(String id,String status,String text){
        synchronized(LOCK){State s=state();if(!JobLifecycle.canFinish(s.status,id,s.id))return false;return prefs.edit().putString("state",status).putString("message",text).putLong("updated",System.currentTimeMillis()).commit();}
    }
    boolean complete(String id,String source,String[] stems,long frames){
        synchronized(LOCK){
            State s=state();if(!JobLifecycle.canFinish(s.status,id,s.id))return false;
            return prefs.edit().putString("state",JobLifecycle.DONE).putInt("progress",100).putString("message","Разделение завершено")
                .putString("result_id",id).putString("result_source",source).putString("result_stems",String.join("|",stems))
                .putLong("result_frames",frames).putLong("updated",System.currentTimeMillis()).commit();
        }
    }
    void reconcile(String activeId){
        synchronized(LOCK){State s=state();if(JobLifecycle.orphaned(s.status,s.id,activeId,System.currentTimeMillis()-s.updated)){finish(s.id,JobLifecycle.FAILED,"Обработка была прервана системой. Запустите её заново.");deleteDirectory(s.id);}}
    }
    static boolean validId(String id){return id!=null&&id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");}
    File folder(String id){if(!validId(id))throw new IllegalArgumentException("Invalid job ID");return new File(new File(ctx.getFilesDir(),"separations"),id);}
    File ensureFolder(String id)throws IOException{File d=folder(id);if(!d.isDirectory()&&!d.mkdirs())throw new IOException("Не удалось создать каталог результата");return d;}
    void deleteDirectory(String id){
        if(!validId(id))return;File d=folder(id);File[] files=d.listFiles();if(files!=null)for(File f:files)if(f.isFile())f.delete();d.delete();
    }
    static final class Result{
        final String id,source;final String[] stems;final File[] files;final long frames;
        Result(String id,String source,String[] stems,File[] files,long frames){this.id=id;this.source=source;this.stems=stems;this.files=files;this.frames=frames;}
    }
    Result result(){
        synchronized(LOCK){
            String id=prefs.getString("result_id",null);if(!validId(id))return null;
            String[] stems=prefs.getString("result_stems","").split("\\|");long frames=prefs.getLong("result_frames",0);
            if((stems.length!=2&&stems.length!=4)||frames<=0)return null;
            File[] files=new File[stems.length];File d=folder(id);
            for(int i=0;i<files.length;i++){files[i]=new File(d,"stem"+i+".wav");if(!files[i].isFile()||files[i].length()!=44L+frames*4L)return null;}
            return new Result(id,prefs.getString("result_source","audio"),stems,files,frames);
        }
    }
}
