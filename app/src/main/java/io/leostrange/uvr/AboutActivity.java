package io.leostrange.uvr;
import android.app.Dialog;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class AboutActivity extends BaseUiActivity{
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean stop=new AtomicBoolean();
    private String version,displayVersion;private TextView status;private Button check,download,release;private ProgressBar progress;private GithubUpdates.Release available;private boolean busy,installRequested,apkReady;
    private static final int INSTALL_PERMISSION=71;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);try{android.content.pm.PackageInfo info=getPackageManager().getPackageInfo(getPackageName(),0);version=info.versionName;displayVersion=version+" ("+(Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode)+")";}catch(Exception e){version="?";displayVersion=version;}
        LinearLayout root=root();header(root,getString(R.string.about_title),getString(R.string.about_back),this::finish);
        LinearLayout app=card(root);LinearLayout identity=row();ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.ic_launcher);icon.setBackground(UiMenus.shape(this,panel,12,0));icon.setClipToOutline(true);identity.addView(icon,new LinearLayout.LayoutParams(dp(48),dp(48)));LinearLayout labels=column();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(12);identity.addView(labels,lp);labels.addView(label("StemLynx",22,fg,true));labels.addView(label(getString(R.string.about_version,displayVersion),13,muted,false));app.addView(identity);
        spacer(app,8);app.addView(label(getString(R.string.about_app_desc),15,fg,false));app.addView(label(getString(R.string.about_app_desc2),13,muted,false));
        contact(app,getString(R.string.about_source_code),GithubUpdates.REPO);
        spacer(root,14);LinearLayout developer=card(root);developer.addView(label(getString(R.string.about_developer_title),19,fg,true));developer.addView(label("Leostrange",16,fg,true));developer.addView(label(getString(R.string.about_developer_bio),14,muted,false));
        Button support=button(getString(R.string.about_buy_coffee),true);developer.addView(support);support.setOnClickListener(v->support());
        contact(developer,"GitHub · Leostrange",AboutData.CONTACTS[0]);contact(developer,getString(R.string.about_telegram_group),AboutData.CONTACTS[1]);contact(developer,AboutData.CONTACTS[2].substring(7),AboutData.CONTACTS[2]);contact(developer,AboutData.CONTACTS[3].substring(7),AboutData.CONTACTS[3]);
        spacer(root,14);LinearLayout updates=card(root);updates.addView(label(getString(R.string.updates_title),19,fg,true));updates.addView(label(getString(R.string.updates_current,displayVersion),14,muted,false));updates.addView(label(getString(R.string.updates_stable_only),12,muted,false));
        status=label("",14,accent,false);updates.addView(status);status.setVisibility(View.GONE);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);updates.addView(progress,new LinearLayout.LayoutParams(-1,dp(12)));progress.setVisibility(View.GONE);
        download=button(getString(R.string.updates_download_apk),true);updates.addView(download);download.setVisibility(View.GONE);download.setOnClickListener(v->{if(apkReady)install();else download();});
        release=button(getString(R.string.updates_open_release),false);updates.addView(release);release.setVisibility(View.GONE);release.setOnClickListener(v->{if(available!=null)open(available.url);});
        check=button(getString(R.string.updates_check),true);updates.addView(check);check.setOnClickListener(v->check());
        Button history=button(getString(R.string.about_changelog),false);updates.addView(history);history.setOnClickListener(v->history());
    }
    private void contact(LinearLayout parent,String text,String url){
        LinearLayout line=row();line.setMinimumHeight(touch());line.setPadding(dp(6),dp(4),dp(6),dp(4));line.setBackground(UiMenus.ripple(this,panel,12,0));TextView t=label(text,14,accent,false);line.addView(t,new LinearLayout.LayoutParams(0,-2,1));line.addView(label("›",24,muted,false));line.setOnClickListener(v->open(url));parent.addView(line,new LinearLayout.LayoutParams(-1,-2));
    }
    private void open(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){Toast.makeText(this,R.string.updates_unavailable_link,Toast.LENGTH_SHORT).show();}}
    private Dialog dialog(String title,LinearLayout content){
        Dialog d=new Dialog(this);d.requestWindowFeature(Window.FEATURE_NO_TITLE);LinearLayout outer=column();outer.setPadding(dp(20),dp(18),dp(20),dp(16));outer.setBackground(UiMenus.shape(this,panel,24,UiMenus.BORDER));outer.addView(label(title,20,fg,true));
        ScrollView scroll=new ScrollView(this);scroll.addView(content);outer.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));Button close=button(getString(R.string.support_close),false);outer.addView(close);close.setOnClickListener(v->d.dismiss());d.setContentView(outer);d.show();
        Window w=d.getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setDimAmount(.22f);w.setLayout(Math.min(dp(440),getResources().getDisplayMetrics().widthPixels-dp(32)),Math.min(dp(620),(int)(getResources().getDisplayMetrics().heightPixels*.83f)));}return d;
    }
    private void support(){
        LinearLayout content=column();content.addView(label(getString(R.string.support_text),14,fg,false));
        String[] names={getString(R.string.support_sber),getString(R.string.support_ozon),"WebMoney"};Button[] buttons=new Button[3];
        for(int i=0;i<3;i++){spacer(content,10);final int index=i;LinearLayout item=card(content);item.setBackground(UiMenus.shape(this,appearance.field,14,appearance.outline()));item.addView(label(names[i],14,muted,true));item.addView(label(AboutData.SUPPORT[i],16,fg,true));buttons[i]=button(getString(i==2?R.string.support_copy_wallet:R.string.support_copy_number),false);item.addView(buttons[i]);
            Runnable copy=()->{ClipboardManager cb=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cb.setPrimaryClip(ClipData.newPlainText("StemLynx support",AboutData.SUPPORT[index]));for(int j=0;j<3;j++)if(buttons[j]!=null)buttons[j].setText(getString(j==2?R.string.support_copy_wallet:R.string.support_copy_number));buttons[index].setText(R.string.support_copied);Toast.makeText(this,R.string.support_copied,Toast.LENGTH_SHORT).show();};
            item.setOnClickListener(v->copy.run());buttons[i].setOnClickListener(v->copy.run());
        }
        dialog(getString(R.string.support_title),content);
    }
    private void state(String message){status.setVisibility(View.VISIBLE);status.setText(message);}
    private void lock(boolean value){busy=value;enabled(check,!value);enabled(download,!value);}
    private void check(){
        if(busy)return;lock(true);available=null;apkReady=false;download.setVisibility(View.GONE);release.setVisibility(View.GONE);state(getString(R.string.updates_checking));
        worker.execute(()->{try{
            GithubUpdates.Release r=GithubUpdates.latest();ReleaseVersion current=ReleaseVersion.parse(version);
            runOnUiThread(()->{if(isDestroyed())return;lock(false);if(r==null){state(getString(R.string.updates_no_app_release));return;}
                if(current==null){state(getString(R.string.updates_error,version));return;}
                if(ReleaseVersion.parse(r.version).compareTo(current)<=0){state(getString(R.string.updates_up_to_date));return;}
                available=r;state(getString(R.string.updates_available,r.version.replaceFirst("^[vV]","")));release.setVisibility(View.VISIBLE);download.setText(R.string.updates_download_apk);download.setVisibility(r.apk.isEmpty()?View.GONE:View.VISIBLE);
            });
        }catch(Exception e){runOnUiThread(()->{if(!isDestroyed()){lock(false);state(getString(R.string.updates_error,message(e))+"\n"+getString(R.string.updates_network_hint));}});}});
    }
    private void download(){
        if(busy||available==null)return;GithubUpdates.Release r=available;lock(true);stop.set(false);progress.setProgress(0);progress.setVisibility(View.VISIBLE);state(getString(R.string.updates_downloading,0));
        worker.execute(()->{try{GithubUpdates.download(this,r,stop,(p,s)->runOnUiThread(()->{if(!isDestroyed()){progress.setProgress(p);state(getString(R.string.updates_downloading,p));}}));
            runOnUiThread(()->{if(!isDestroyed()){lock(false);progress.setVisibility(View.GONE);apkReady=true;download.setText(R.string.updates_install);state(getString(R.string.updates_install));install();}});
        }catch(Exception e){runOnUiThread(()->{if(!isDestroyed()){lock(false);progress.setVisibility(View.GONE);state(getString(R.string.updates_download_failed,message(e)));}});}});
    }
    private void install(){
        if(!apkReady)return;if(new JobStore(this).state().busy()||SeparationService.activeId!=null){state(getString(R.string.updates_job_busy));return;}
        try{
            GithubUpdates.verify(this,UpdateProvider.file(this));
            if(!getPackageManager().canRequestPackageInstalls()){installRequested=true;state(getString(R.string.updates_install_permission));startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())),INSTALL_PERMISSION);return;}
            installRequested=false;Uri uri=UpdateProvider.uri(this);Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("StemLynx update",uri));startActivity(i);
        }catch(Exception e){state(getString(R.string.updates_download_failed,message(e)));}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==INSTALL_PERMISSION&&installRequested){installRequested=false;if(getPackageManager().canRequestPackageInstalls())install();}}
    private void history(){
        LinearLayout content=column();String builtin=getString(R.string.changelog_050_dev)+"\n\n"+getString(R.string.changelog_042)+"\n\n"+getString(R.string.changelog_041);TextView text=label(builtin,14,fg,false);content.addView(text);Dialog dlg=dialog(getString(R.string.about_changelog),content);
        boolean ru=getResources().getConfiguration().getLocales().get(0).getLanguage().equals("ru");
        worker.execute(()->{try{String remote=GithubUpdates.history(ru);runOnUiThread(()->{if(!isDestroyed()&&dlg.isShowing()&&!remote.isEmpty())text.setText(builtin+"\n\n"+remote);});}catch(Exception ignored){}});
    }
    private String message(Exception e){return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
    @Override protected void onDestroy(){stop.set(true);worker.shutdownNow();super.onDestroy();}
}
