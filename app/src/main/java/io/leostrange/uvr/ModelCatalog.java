package io.leostrange.uvr;

import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class ModelCatalog {
    private static final String MIRROR="https://github.com/Leostrange/StemLynx/releases/download/models-v1/";
    private static final String BASE="https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/";
    static final class Item {
        final String name,file,description,modelHash,sha256; final long size;
        Item(String name,String file,String description,long size,String modelHash,String sha256){this.name=name;this.file=file;this.description=description;this.size=size;this.modelHash=modelHash;this.sha256=sha256;}
        @Override public String toString(){return name+" · "+String.format(java.util.Locale.ROOT,"%.1f МБ",size/1e6)+"\n"+description;}
    }
    static final Item[] ITEMS={
        new Item("UVR Main","UVR_MDXNET_Main.onnx","Вокал / инструментал",66759214,"53c4baf4d12c3e6c3831bb8f5b532b93","8289784cda38543ff431add4070662813311a8cccfc0112ca82f76d9dba2b4ca"),
        new Item("Inst HQ 3","UVR-MDX-NET-Inst_HQ_3.onnx","Модель с упором на инструментал",66759214,"55657dd70583b0fedfba5f67df11d711","317554b07fe1ea5279a77f2b1520a41ea4b93432560c4ffd08792c30fddf9adc"),
        new Item("Inst HQ 5","UVR-MDX-NET-Inst_HQ_5.onnx","Альтернативная модель инструментала",59074342,"cb790d0c913647ced70fc6b38f5bea1a","811cb24095d865763752310848b7ec86aeede0626cb05749ab35350e46897000"),
        new Item("Voc FT","UVR-MDX-NET-Voc_FT.onnx","Выделение вокала",66762490,"77d07b2667ddf05b9e3175941b4454a0","534b2070fcc7df514b13ef660dc8cbb328679c2374d04354a5c42bb14ecce111"),
        new Item("Kim Vocal 2","Kim_Vocal_2.onnx","Выделение вокала",66759214,"970b3f9492014d18fefeedfe4773cb42","ce74ef3b6a6024ce44211a07be9cf8bc6d87728cc852a68ab34eb8e58cde9c8b"),
        new Item("Karaoke 2","UVR_MDXNET_KARA_2.onnx","Караоке, вокальная компонента",52786726,"1d64a6d2c30f709b8c9b4ce1366d96ee","bf32e15105a09c0f7dddd2b67346146334d6f3ecb399ed7638eba2ab07cbf5f4"),
        new Item("Kuielab B Vocals","kuielab_b_vocals.onnx","Извлечение вокала",29703204,"6b31de20e84392859a3d09d43f089515","9b7dcb9d878acb0f3e64ff3fd27750faae96577013f6d50f5996875bf4250713"),
        new Item("Kuielab B Bass","kuielab_b_bass.onnx","Извлечение баса",29703204,"c3b29bdce8c4fa17ec609e16220330ab","b4b7080fe501d0bece62076c5d4eda4d6590c5207ed78ec84a57bac0740a061d"),
        new Item("Kuielab B Drums","kuielab_b_drums.onnx","Извлечение ударных",21930313,"4910e7827f335048bdac11fa967772f9","a6fecee758059b33ed99f6dabba297439b3e7cacfac4b1097bd324aff8052208"),
        new Item("Kuielab B Other","kuielab_b_other.onnx","Извлечение прочих инструментов",29703204,"65ab5919372a128e4167f5e01a8fda85","b0d0b63950ac332333fea2d58f68c92fd3ab0aae071398c2a8beeae1ad15b655")
    };
    static void verifyKnown(File f,String modelHash)throws Exception{
        for(Item item:ITEMS)if(item.modelHash.equals(modelHash)){
            if(f.length()!=item.size||!item.sha256.equals(sha256(f)))throw new IOException("SHA-256 модели не совпадает с проверенным файлом");
            return;
        }
    }
    static String sha256(File f)throws Exception{
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        try(InputStream in=new BufferedInputStream(new FileInputStream(f))){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}
        StringBuilder s=new StringBuilder();for(byte b:md.digest())s.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return s.toString();
    }
    static void download(Item item,File dest,AtomicBoolean stop,Separator.Progress progress)throws Exception{
        // Prefer StemLynx release assets when available; only missing assets fall back.
        if(downloadFrom(MIRROR,item,dest,stop,progress,true))return;
        downloadFrom(BASE,item,dest,stop,progress,false);
    }
    private static boolean downloadFrom(String base,Item item,File dest,AtomicBoolean stop,Separator.Progress progress,boolean allowMissing)throws Exception{
        URL url=new URL(base+item.file);
        HttpURLConnection conn=(HttpURLConnection)url.openConnection();
        conn.setConnectTimeout(20000);conn.setReadTimeout(20000);
        conn.setInstanceFollowRedirects(true);conn.setRequestProperty("Accept-Encoding","identity");
        try{
            int code=conn.getResponseCode();
            if(allowMissing&&(code==404||code==410))return false;
            if(code!=200)throw new IOException("Ошибка загрузки HTTP "+code);
            if(!"https".equalsIgnoreCase(conn.getURL().getProtocol()))throw new IOException("Небезопасный адрес загрузки");
            long declared=conn.getContentLengthLong();
            if(declared>0&&declared!=item.size)throw new IOException("Размер модели отличается от каталога");
            long count=0;int last=-1;
            try(InputStream in=new BufferedInputStream(conn.getInputStream());OutputStream out=new BufferedOutputStream(new FileOutputStream(dest))){
                byte[] b=new byte[65536];int n;
                while((n=in.read(b))!=-1){AudioDecode.check(stop);count+=n;if(count>item.size)throw new IOException("Размер модели превышает каталог");out.write(b,0,n);
                    int pct=(int)(100*count/item.size);if(pct!=last){last=pct;progress.update(pct,"Загрузка "+item.name+" · "+pct+"%");}
                }
            }
            if(count!=item.size)throw new IOException("Загрузка модели неполная");
            AudioDecode.check(stop);
            if(!item.modelHash.equals(ModelConfig.hash(dest))||!item.sha256.equals(sha256(dest)))throw new IOException("Контрольная сумма модели не совпадает");
        return true;
        }finally{conn.disconnect();}
    }
}
