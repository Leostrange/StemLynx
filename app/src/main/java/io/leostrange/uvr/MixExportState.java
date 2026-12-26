package io.leostrange.uvr;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Process-wide export ownership survives activity recreation and blocks replacing its source files. */
final class MixExportState {
    static final MixExportState INSTANCE=new MixExportState();
    static final class Snapshot{
        final String token,job,message;final int progress;final boolean busy,cancelling;final long updated;
        Snapshot(String token,String job,String message,int progress,boolean busy,boolean cancelling,long updated){this.token=token;this.job=job;this.message=message;this.progress=progress;this.busy=busy;this.cancelling=cancelling;this.updated=updated;}
    }
    private String token,job,message="";private int progress;private long updated;private boolean busy,mix;private AtomicBoolean stop;
    synchronized Snapshot snapshot(){return new Snapshot(token,job,message,progress,busy,busy&&stop.get(),updated);}
    synchronized String begin(String job){return begin(job,true);}
    synchronized String begin(String job,boolean mix){
        if(busy||job==null)return null;
        token=UUID.randomUUID().toString();this.job=job;this.mix=mix;message="Подготовка экспорта…";progress=0;busy=true;updated=System.currentTimeMillis();stop=new AtomicBoolean();return token;
    }
    synchronized AtomicBoolean cancellation(String token){return busy&&this.token.equals(token)?stop:null;}
    synchronized void update(String token,int p){update(token,p,null);}
    synchronized void update(String token,int p,String label){if(cancellation(token)!=null&&!stop.get()){progress=Math.max(progress,Math.min(99,p));message=label==null?(mix?"Экспорт микса…":"Экспорт дорожек…"):label;}}
    synchronized boolean cancel(String token){if(cancellation(token)==null)return false;stop.set(true);message="Отмена экспорта…";return true;}
    synchronized boolean finish(String token,boolean ok,String text){if(cancellation(token)==null)return false;busy=false;updated=System.currentTimeMillis();message=text;if(ok)progress=100;return true;}
}
