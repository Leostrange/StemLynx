package io.leostrange.uvr;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class GithubUpdates {
    static final String REPO="https://github.com/Leostrange/StemLynx", RELEASES=REPO+"/releases";
    static final String API="https://api.github.com/repos/Leostrange/StemLynx/releases";
    static final class Release{
        final String version,url,apk,digest,body;final long size;
        Release(JSONObject r){version=r.optString("tag_name");url=r.optString("html_url",RELEASES);body=r.optString("body");String a="",d="";long n=0;
            JSONArray assets=r.optJSONArray("assets");if(assets!=null)for(int i=0;i<assets.length();i++){JSONObject j=assets.optJSONObject(i);if(j==null)continue;String name=j.optString("name").toLowerCase(Locale.ROOT),u=j.optString("browser_download_url");if(name.endsWith(".apk")&&u.startsWith(RELEASES+"/download/")){a=u;d=j.optString("digest");n=j.optLong("size");if(name.contains("arm64"))break;}}
            apk=a;digest=d;size=n;
        }
    }
    static String json(String url,boolean allow404)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(15000);c.setReadTimeout(15000);c.setRequestProperty("Accept","application/vnd.github+json");c.setRequestProperty("User-Agent","StemLynx-Android");c.setInstanceFollowRedirects(true);
        try{int status=c.getResponseCode();if(status==404&&allow404)return null;if(status!=200)throw new IOException("GitHub HTTP "+status);try(InputStream in=c.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(b.size()+n>4000000)throw new IOException("Response too large");b.write(buf,0,n);}return b.toString("UTF-8");}}finally{c.disconnect();}
    }
    static boolean stable(JSONObject r){ReleaseVersion v=ReleaseVersion.parse(r.optString("tag_name"));return v!=null&&!v.prerelease&&!r.optBoolean("draft")&&!r.optBoolean("prerelease");}
    static Release latest()throws Exception{
        String raw=json(API+"/latest",true);if(raw!=null){JSONObject j=new JSONObject(raw);if(stable(j))return new Release(j);}
        JSONArray list=new JSONArray(json(API+"?per_page=30",false));Release best=null;
        for(int i=0;i<list.length();i++){JSONObject j=list.optJSONObject(i);if(j==null||!stable(j))continue;Release r=new Release(j);if(best==null||ReleaseVersion.parse(r.version).compareTo(ReleaseVersion.parse(best.version))>0)best=r;}
        return best;
    }
    static String history(boolean ru)throws Exception{
        JSONArray list=new JSONArray(json(API+"?per_page=30",false));StringBuilder text=new StringBuilder();Set<String> seen=new HashSet<>();
        for(int i=0;i<list.length();i++){JSONObject j=list.optJSONObject(i);if(j==null||j.optBoolean("draft"))continue;Release r=new Release(j);String tag=r.version.replaceFirst("^[vV]","");if(ReleaseVersion.parse(tag)==null||tag.equals("0.5.0-alpha02")||tag.equals("0.5.0-alpha01")||tag.equals("0.4.1-alpha")||tag.equals("0.4.0-alpha")||!seen.add(tag))continue;
            text.append(tag).append("\n");if(ru)text.append(clean(r.body)).append("\n");text.append("\n");}
        return text.toString().trim();
    }
    static String clean(String s){StringBuilder b=new StringBuilder();boolean code=false;int count=0;for(String line:s.split("\\r?\\n")){line=line.trim();if(line.startsWith("```")){code=!code;continue;}if(code||line.isEmpty()||line.startsWith("|")||line.matches("(?i).*\\b[0-9a-f]{32,}\\b.*")||line.toLowerCase(Locale.ROOT).contains("sha-256"))continue;line=line.replaceFirst("^#+\\s*","").replaceAll("\\[([^\\]]+)\\]\\([^)]+\\)","$1").replace("**","").replace("`","").replaceFirst("^[-*]\\s*","");if(!line.isEmpty()){b.append("• ").append(line).append("\n");if(++count>=12)break;}}return b.toString().trim();}
    static void download(Context context,Release r,AtomicBoolean stop,Separator.Progress progress)throws Exception{
        if(r.apk.isEmpty()||!r.apk.startsWith(RELEASES+"/download/"))throw new IOException("Invalid download URL");
        File dest=UpdateProvider.file(context),dir=dest.getParentFile();if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cache unavailable");
        File tmp=File.createTempFile("update-",".part",dir);
        HttpURLConnection c=(HttpURLConnection)new URL(r.apk).openConnection();c.setConnectTimeout(30000);c.setReadTimeout(60000);c.setInstanceFollowRedirects(true);c.setRequestProperty("User-Agent","StemLynx-Android");
        try{if(c.getResponseCode()!=200||!"https".equals(c.getURL().getProtocol()))throw new IOException("GitHub download failed");long total=r.size>0?r.size:c.getContentLengthLong(),done=0;int last=-1;
            try(InputStream in=c.getInputStream();OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){AudioDecode.check(stop);done+=n;if(done>300L*1024*1024||(total>0&&done>total))throw new IOException("APK size mismatch");out.write(b,0,n);int pct=total>0?(int)(100*done/total):0;if(pct!=last){last=pct;progress.update(pct,"");}}}
            if(done==0||(total>0&&done!=total))throw new IOException("Incomplete APK");if(r.digest.startsWith("sha256:")&&!r.digest.substring(7).equalsIgnoreCase(ModelCatalog.sha256(tmp)))throw new IOException("SHA-256 mismatch");
            verify(context,tmp);AudioDecode.check(stop);if(!tmp.renameTo(dest))throw new IOException("Cannot save APK");
        }finally{c.disconnect();tmp.delete();}
    }
    static void verify(Context c,File f)throws Exception{
        PackageManager pm=c.getPackageManager();int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo installed=pm.getPackageInfo(c.getPackageName(),flags),update=pm.getPackageArchiveInfo(f.getAbsolutePath(),flags);
        if(update==null||!c.getPackageName().equals(update.packageName))throw new IOException("APK package mismatch");
        long old=Build.VERSION.SDK_INT>=28?installed.getLongVersionCode():installed.versionCode, next=Build.VERSION.SDK_INT>=28?update.getLongVersionCode():update.versionCode;if(next<=old)throw new IOException("APK is not a newer build");
        Signature[] a=Build.VERSION.SDK_INT>=28?installed.signingInfo.getApkContentsSigners():installed.signatures,b=Build.VERSION.SDK_INT>=28?update.signingInfo.getApkContentsSigners():update.signatures;
        if(a==null||b==null||a.length==0||!new HashSet<>(Arrays.asList(a)).equals(new HashSet<>(Arrays.asList(b))))throw new IOException("APK signature mismatch");
    }
}
