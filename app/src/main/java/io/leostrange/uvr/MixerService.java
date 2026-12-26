package io.leostrange.uvr;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.media.session.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** A single AudioTrack mixes the WAV files frame by frame (no independent players/drift). */
public final class MixerService extends Service {
    static final String PLAY="mixer.PLAY",PAUSE="mixer.PAUSE",STOP="mixer.STOP",TOGGLE="mixer.TOGGLE";
    private static final String CHANNEL="stem_playback";private static final int NOTICE=4201;
    private final MixerState state=MixerState.INSTANCE;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final AtomicBoolean closing=new AtomicBoolean();
    private MediaSession session;private AudioManager audio;private AudioFocusRequest focus;
    private PowerManager.WakeLock wakeLock;private NotificationManager notifications;private JobStore.Result result;private Thread worker;
    private boolean focused,registered;private long lastPosition=-1;private boolean lastPlaying;
    private final BroadcastReceiver noisy=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){pause();}};
    private final Runnable ticker=new Runnable(){public void run(){if(closing.get())return;refresh(false);main.postDelayed(this,500);}};
    @Override public void onCreate(){
        super.onCreate();audio=getSystemService(AudioManager.class);notifications=getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL,"Воспроизведение дорожек",NotificationManager.IMPORTANCE_LOW));
        wakeLock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"StemLynx:Mixer");wakeLock.setReferenceCounted(false);
        session=new MediaSession(this,"StemLynxMixer");session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS|MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){play();}
            @Override public void onPause(){pause();}
            @Override public void onStop(){stopSelf();}
            @Override public void onSeekTo(long ms){if(result!=null)state.seek(PcmMixer.toFrame(ms,result.frames));refresh(true);}
        });
        AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs).setOnAudioFocusChangeListener(change->{if(change<0)pause();},main).build();
        try{IntentFilter f=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(noisy,f);registered=true;}catch(Exception ignored){}
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(i==null||STOP.equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
        if(result==null){
            result=new JobStore(this).result();
            if(result==null||new JobStore(this).state().busy()){stopSelf();return START_NOT_STICKY;}
            state.select(result);session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,result.source).putString(MediaMetadata.METADATA_KEY_ARTIST,"StemLynx · Микшер").putLong(MediaMetadata.METADATA_KEY_DURATION,result.frames*1000/44100).build());
            session.setActive(true);
            try{if(Build.VERSION.SDK_INT>=29)startForeground(NOTICE,notice(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);else startForeground(NOTICE,notice());}
            catch(Exception e){state.fail(result.id,"Не удалось запустить плеер");stopSelf();return START_NOT_STICKY;}
            final JobStore.Result r=result;worker=new Thread(()->stream(r),"stem-audio");worker.start();main.post(ticker);
        }
        if(PAUSE.equals(i.getAction()))pause();else if(TOGGLE.equals(i.getAction())&&state.snapshot().playing)pause();else play();
        return START_NOT_STICKY;
    }
    private void play(){if(result==null||closing.get())return;if(!result.id.equals(state.snapshot().id)){stopSelf();return;}if(!focused){focused=audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;}if(focused){state.play();if(!wakeLock.isHeld())wakeLock.acquire();}else state.fail(result.id,"Не получен доступ к аудиофокусу");refresh(true);}
    private void pause(){if(result==null||!result.id.equals(state.snapshot().id))return;state.pause();state.persistFor(result.id);if(focused){audio.abandonAudioFocusRequest(focus);focused=false;}refresh(true);}
    private PendingIntent action(String action,int code){return PendingIntent.getService(this,code,new Intent(this,MixerService.class).setAction(action),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
    private Notification notice(){
        MixerState.Snapshot s=state.snapshot();PendingIntent open=PendingIntent.getActivity(this,4205,new Intent(this,MixerActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(result==null?"StemLynx":result.source).setContentText("Микшер дорожек").setContentIntent(open).setVisibility(Notification.VISIBILITY_PUBLIC).setOnlyAlertOnce(true).setOngoing(s.playing)
            .addAction(new Notification.Action.Builder(s.playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,s.playing?"Пауза":"Играть",action(TOGGLE,4202)).build())
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Стоп",action(STOP,4203)).build())
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1)).build();
    }
    private void refresh(boolean forced){
        if(result==null||closing.get())return;MixerState.Snapshot s=state.snapshot();
        if(!result.id.equals(s.id)){stopSelf();return;}
        if(!s.playing){if(focused){audio.abandonAudioFocusRequest(focus);focused=false;}if(wakeLock.isHeld())wakeLock.release();}
        if(forced||s.playing!=lastPlaying||Math.abs(s.ms()-lastPosition)>=1000){
            session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_STOP|PlaybackState.ACTION_SEEK_TO).setState(s.playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,s.ms(),s.playing?1f:0f).build());
            if(forced||s.playing!=lastPlaying)notifications.notify(NOTICE,notice());lastPlaying=s.playing;lastPosition=s.ms();
        }
    }
    private AudioTrack createTrack(){
        int min=AudioTrack.getMinBufferSize(44100,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT);
        if(min<=0)throw new IllegalStateException("PCM недоступен");
        AudioTrack track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate(44100).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(Math.max(min,8192)).setTransferMode(AudioTrack.MODE_STREAM).build();
        if(track.getState()!=AudioTrack.STATE_INITIALIZED){track.release();throw new IllegalStateException("Не удалось открыть аудиовыход");}return track;
    }
    private void stream(JobStore.Result r){
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
        RandomAccessFile[] in=new RandomAccessFile[r.files.length];RandomAccessFile original=null;AudioTrack track=null;long epoch=-1,base=0,next=0;int pending=0,offset=0;
        byte[][] data=new byte[in.length][4096];byte[][] referenceData={new byte[4096]};float[] unity={1};short[] mixed=new short[2048];MixDsp.Processor dsp=new MixDsp.Processor(MixDsp.Spec.neutral(new float[in.length])),referenceDsp=new MixDsp.Processor(MixDsp.Spec.neutral(unity));
        try{
            for(int k=0;k<in.length;k++)in[k]=new RandomAccessFile(r.files[k],"r");
            File ref=ReferenceWave.available(r.files[0].getParentFile(),r.frames);
            if(ref!=null)try{original=new RandomAccessFile(ref,"r");}catch(IOException ignored){}
            if(original==null)state.disableReference(r.id);
            while(!closing.get()){
                MixerState.PlaybackSnapshot s=state.playbackSnapshot();if(!r.id.equals(s.id))break;
                if(track!=null){
                    long end=LoopRange.limit(s.loop,s.loopEnd,r.frames);long played=Math.min(end,base+Integer.toUnsignedLong(track.getPlaybackHeadPosition()));
                    state.position(r.id,epoch,played);
                    if(!s.playing||epoch!=s.revision){track.pause();track.flush();track.release();track=null;pending=offset=0;}
                    else if(played>=end){track.release();track=null;if(s.loop)state.loopBack(r.id,epoch);else state.ended(r.id,epoch);continue;}
                }
                if(!s.playing){Thread.sleep(25);continue;}
                if(track==null){
                    s=state.playbackSnapshot();if(!s.playing)continue;epoch=s.revision;base=next=s.position;
                    if(next>=LoopRange.limit(s.loop,s.loopEnd,r.frames)){if(s.loop)state.loopBack(r.id,epoch);else state.ended(r.id,epoch);continue;}
                    MixDsp.Spec startSpec=s.spec();dsp.update(startSpec);dsp.reset();
                    // Warm stateful effects using at most 250 ms of earlier PCM, without playing it.
                    long warm=!s.original&&startSpec.hasHistory()?Math.max(0,next-11025):next;
                    for(RandomAccessFile f:in)f.seek(44+warm*4);
                    while(warm<next&&!closing.get()){
                        int n=(int)Math.min(1024,next-warm);
                        for(int k=0;k<in.length;k++)in[k].readFully(data[k],0,n*4);
                        dsp.mix(data,mixed,n*2,warm,r.frames);warm+=n;
                    }
                    if(closing.get())break;
                    for(RandomAccessFile f:in)f.seek(44+next*4);if(original!=null)original.seek(44+next*4);
                    MixerState.PlaybackSnapshot live=state.playbackSnapshot();if(!live.playing||live.revision!=epoch||!r.id.equals(live.id))continue;
                    SpectrumMonitor.INSTANCE.restart(r.id,epoch);track=createTrack();track.play();pending=offset=0;
                }
                long end=LoopRange.limit(s.loop,s.loopEnd,r.frames);
                if(pending==0&&next<end){
                    int frames=(int)Math.min(1024,end-next);
                    if(s.original&&original!=null){
                        original.readFully(referenceData[0],0,frames*4);int clipped=referenceDsp.mix(referenceData,mixed,frames*2,next,r.frames);state.meter(r.id,epoch,referenceDsp.peak(),clipped);
                    }else{
                        for(int k=0;k<in.length;k++)in[k].readFully(data[k],0,frames*4);
                        dsp.update(s.spec());int clipped=dsp.mix(data,mixed,frames*2,next,r.frames);state.meter(r.id,epoch,dsp.peak(),clipped);
                    }
                    pending=frames*2;offset=0;next+=frames;
                }
                if(pending>0){int n=track.write(mixed,offset,pending,AudioTrack.WRITE_NON_BLOCKING);if(n<0)throw new IOException("Ошибка аудиовыхода: "+n);if(n>0)SpectrumMonitor.INSTANCE.offer(r.id,epoch,mixed,offset,n);pending-=n;offset+=n;if(n==0)Thread.sleep(5);}else Thread.sleep(10);
            }
        }catch(InterruptedException ignored){}catch(Exception e){state.fail(r.id,"Ошибка воспроизведения: "+e.getMessage());main.post(()->stopSelf());}
        finally{if(track!=null){try{track.pause();track.flush();}catch(Exception ignored){}track.release();}for(RandomAccessFile f:in)if(f!=null)try{f.close();}catch(IOException ignored){}if(original!=null)try{original.close();}catch(IOException ignored){}}
    }
    @Override public void onDestroy(){
        closing.set(true);if(result!=null&&result.id.equals(state.snapshot().id)){state.pause();state.persistFor(result.id);}if(worker!=null)worker.interrupt();main.removeCallbacksAndMessages(null);if(focused)audio.abandonAudioFocusRequest(focus);if(registered)unregisterReceiver(noisy);
        if(wakeLock!=null&&wakeLock.isHeld())wakeLock.release();if(session!=null){session.setActive(false);session.release();}stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
