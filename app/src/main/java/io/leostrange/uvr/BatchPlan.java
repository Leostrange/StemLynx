package io.leostrange.uvr;

import java.util.Locale;
import java.io.InterruptedIOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;
final class BatchPlan {
    static final int MAX_FILES=20;
    interface Item {void run(int index)throws Exception;}
    static void execute(int count,AtomicBoolean stop,Item item,IntConsumer completed)throws Exception{
        executeFrom(count,0,stop,item,completed);
    }
    static void executeFrom(int count,int start,AtomicBoolean stop,Item item,IntConsumer completed)throws Exception{
        if(start<0||start>count||count<2||count>MAX_FILES)throw new IllegalArgumentException("Invalid queue size");
        for(int i=start;i<count;i++){
            if(stop.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Отменено");
            item.run(i);
            completed.accept(i+1);
        }
    }
    static int progress(int index,int total,int separation,int export){
        if(total<1||index<0||index>=total)throw new IllegalArgumentException("Invalid queue position");
        int local=Math.max(0,Math.min(100,separation))*90/100+Math.max(0,Math.min(100,export))*10/100;
        return (index*100+local)/total;
    }
    static String folderName(String source,int index,String id){
        String base=source==null?"audio":source.replaceFirst("\\.[^.]+$","").replaceAll("[^\\p{L}\\p{N}._ -]","_").trim();
        if(base.isEmpty()||base.equals(".")||base.equals(".."))base="audio";
        if(base.length()>80)base=base.substring(0,80);
        return String.format(Locale.ROOT,"%02d_%s_%s",index+1,base,id.substring(0,8));
    }
}
