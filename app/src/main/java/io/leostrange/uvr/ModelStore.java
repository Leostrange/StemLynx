package io.leostrange.uvr;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.util.*;
import java.nio.file.*;

final class ModelStore {
    final Context ctx;
    final File dir;
    final SharedPreferences prefs;
    ModelStore(Context ctx,SharedPreferences prefs)throws IOException{
        this.ctx=ctx;this.prefs=prefs;dir=new File(ctx.getFilesDir(),"models");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Не удалось создать каталог моделей");
    }
    static final class Entry{
        final String id,name;final File file;final ModelConfig config;
        Entry(String id,String name,File file,ModelConfig cfg){this.id=id;this.name=name;this.file=file;this.config=cfg;}
        boolean custom(){return id.length()==64;}
        public String toString(){return name;}
    }
    static void verifyEntry(Entry entry)throws Exception{
        if(entry.custom()){
            if(!entry.id.equals(ModelCatalog.sha256(entry.file)))throw new IOException("SHA-256 пользовательской модели не совпадает. Импортируйте её заново.");
        }else{
            ModelCatalog.verifyKnown(entry.file,entry.id);
            if(!entry.id.equals(ModelConfig.hash(entry.file)))throw new IOException("Хэш модели не совпадает. Импортируйте её заново.");
        }
    }
    Entry install(File tmp,String name)throws Exception{
        String id=ModelConfig.hash(tmp);ModelConfig cfg=ModelConfig.loadHash(ctx,id);ModelCatalog.verifyKnown(tmp,id);
        Entry previous=AppSettings.selected(list(),prefs.getString("selectedModel",""));
        File dest=new File(dir,id+".onnx");
        Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.REPLACE_EXISTING);
        prefs.edit().putString("name."+id,name).putString("selectedModel",previous==null?id:previous.id).apply();
        return new Entry(id,name,dest,cfg);
    }
    Entry installCustom(File tmp,String name,String sha,ModelConfig cfg)throws Exception{
        if(!sha.matches("[a-f0-9]{64}")||!sha.equals(ModelCatalog.sha256(tmp))||CustomMdx.decode(CustomMdx.encode(cfg))==null)
            throw new IOException("Проверка пользовательской модели не пройдена");
        Entry previous=AppSettings.selected(list(),prefs.getString("selectedModel",""));
        File dest=new File(dir,sha+".onnx");
        boolean exists=dest.isFile();
        if(exists&&!sha.equals(ModelCatalog.sha256(dest)))throw new IOException("Установленный файл повреждён; удалите его перед повторным импортом");
        if(!exists)Files.move(tmp.toPath(),dest.toPath());
        if(!prefs.edit().putString("custom."+sha,CustomMdx.encode(cfg)).putString("name."+sha,name)
                .putString("selectedModel",previous==null?sha:previous.id).commit()){
            if(!exists)dest.delete();throw new IOException("Не удалось сохранить параметры модели");
        }
        return new Entry(sha,name,dest,cfg);
    }
    void updateCustom(Entry entry,ModelConfig cfg)throws IOException{
        if(!entry.custom()||!entry.file.isFile()||cfg.freq!=entry.config.freq||cfg.frames!=entry.config.frames||CustomMdx.decode(CustomMdx.encode(cfg))==null)
            throw new IOException("Нельзя изменить размеры тензора");
        if(!prefs.edit().putString("custom."+entry.id,CustomMdx.encode(cfg)).commit())throw new IOException("Не удалось сохранить параметры");
    }
    void migrate()throws Exception{
        File old=new File(ctx.getFilesDir(),"model.onnx");
        if(old.isFile()){install(old,prefs.getString("modelName","MDX-Net"));if(old.exists())old.delete();}
    }
    List<Entry> list(){
        ArrayList<Entry> entries=new ArrayList<>();File[] files=dir.listFiles();
        if(files!=null)for(File f:files){
            String filename=f.getName();if(!f.isFile()||!filename.matches("(?:[a-f0-9]{32}|[a-f0-9]{64})\\.onnx"))continue;
            String id=filename.substring(0,filename.length()-5);
            try{ModelConfig cfg=id.length()==64?CustomMdx.decode(prefs.getString("custom."+id,"")):ModelConfig.loadHash(ctx,id);if(cfg!=null)entries.add(new Entry(id,prefs.getString("name."+id,id),f,cfg));}catch(Exception ignored){}
        }
        entries.sort(Comparator.comparing(e->e.name.toLowerCase(Locale.ROOT)));return entries;
    }
    boolean delete(Entry entry){
        if(!entry.file.delete())return false;
        SharedPreferences.Editor editor=prefs.edit().remove("name."+entry.id).remove("custom."+entry.id);if(entry.id.equals(prefs.getString("selectedModel","")))editor.remove("selectedModel");editor.apply();return true;
    }
}
