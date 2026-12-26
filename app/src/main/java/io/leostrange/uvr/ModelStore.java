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
        public String toString(){return name;}
    }
    Entry install(File tmp,String name)throws Exception{
        String id=ModelConfig.hash(tmp);ModelConfig cfg=ModelConfig.loadHash(ctx,id);ModelCatalog.verifyKnown(tmp,id);
        Entry previous=AppSettings.selected(list(),prefs.getString("selectedModel",""));
        File dest=new File(dir,id+".onnx");
        Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.REPLACE_EXISTING);
        prefs.edit().putString("name."+id,name).putString("selectedModel",previous==null?id:previous.id).apply();
        return new Entry(id,name,dest,cfg);
    }
    void migrate()throws Exception{
        File old=new File(ctx.getFilesDir(),"model.onnx");
        if(old.isFile()){install(old,prefs.getString("modelName","MDX-Net"));if(old.exists())old.delete();}
    }
    List<Entry> list(){
        ArrayList<Entry> entries=new ArrayList<>();File[] files=dir.listFiles();
        if(files!=null)for(File f:files){
            String filename=f.getName();if(!f.isFile()||!filename.matches("[a-f0-9]{32}\\.onnx"))continue;
            String id=filename.substring(0,32);
            try{entries.add(new Entry(id,prefs.getString("name."+id,id),f,ModelConfig.loadHash(ctx,id)));}catch(Exception ignored){}
        }
        entries.sort(Comparator.comparing(e->e.name.toLowerCase(Locale.ROOT)));return entries;
    }
    boolean delete(Entry entry){
        if(!entry.file.delete())return false;
        SharedPreferences.Editor editor=prefs.edit().remove("name."+entry.id);if(entry.id.equals(prefs.getString("selectedModel","")))editor.remove("selectedModel");editor.apply();return true;
    }
}
