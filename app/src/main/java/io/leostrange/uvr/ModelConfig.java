package io.leostrange.uvr;
import android.content.Context;
import org.json.JSONObject;
import java.io.*;
import java.security.MessageDigest;
import java.util.Locale;

final class ModelConfig {
    final int fft, freq, frames;
    final float compensation;
    final String stem;
    ModelConfig(int fft, int freq, int frames, float compensation, String stem) {
        if (fft < 1024 || fft > 16384 || fft % 2 != 0 || freq < 4 || freq > fft/2+1 ||
            frames < 16 || frames > 512 || (long)freq*frames*4 > 8_388_608 ||
            1024L*(frames-1) <= fft || !Float.isFinite(compensation) || compensation <= 0 || compensation > 5)
            throw new IllegalArgumentException("Неподдерживаемые параметры MDX");
        this.fft=fft; this.freq=freq; this.frames=frames; this.compensation=compensation; this.stem=stem;
    }
    static String hash(File model) throws Exception {
        MessageDigest md=MessageDigest.getInstance("MD5");
        try(RandomAccessFile r=new RandomAccessFile(model,"r")){
            r.seek(Math.max(0,r.length()-10000L*1024));
            byte[] b=new byte[65536]; int n; while((n=r.read(b))!=-1) md.update(b,0,n);
        }
        StringBuilder s=new StringBuilder(); for(byte b:md.digest()) s.append(String.format(Locale.ROOT,"%02x",b&255)); return s.toString();
    }
    static byte[] readAll(InputStream in)throws IOException{ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)o.write(b,0,n);return o.toByteArray();}
    static ModelConfig load(Context c,File f)throws Exception{return loadHash(c,hash(f));}
    static ModelConfig loadHash(Context c,String hash)throws Exception{
        ModelConfig cfg=findHash(c,hash);
        if(cfg==null)throw new IOException("Модель отсутствует в каталоге MDX UVR 6.0.3");
        return cfg;
    }
    static ModelConfig findHash(Context c,String hash)throws Exception{
        try(InputStream in=c.getAssets().open("mdx_model_data.json")){
            JSONObject all=new JSONObject(new String(readAll(in),java.nio.charset.StandardCharsets.UTF_8));
            JSONObject j=all.optJSONObject(hash);
            if(j==null)return null;
            return new ModelConfig(j.getInt("mdx_n_fft_scale_set"),j.getInt("mdx_dim_f_set"),1<<j.getInt("mdx_dim_t_set"),(float)j.getDouble("compensate"),j.getString("primary_stem"));
        }
    }
    String other(){return stem.equalsIgnoreCase("Instrumental")?"Vocals":stem.equalsIgnoreCase("Vocals")?"Instrumental":"Residual";}
}
