package io.leostrange.uvr;

import java.util.*;

final class HistoryFilter {
    static final String[] LABELS={"Сначала новые","Сначала старые","По названию","По размеру · большие"};
    static List<ResultHistory.Entry> apply(List<ResultHistory.Entry> entries,String query,int order){
        String q=query==null?"":query.trim().toLowerCase(Locale.ROOT);
        List<ResultHistory.Entry> out=new ArrayList<>();
        for(ResultHistory.Entry e:entries)if(e.source.toLowerCase(Locale.ROOT).contains(q))out.add(e);
        Comparator<ResultHistory.Entry> byDate=Comparator.comparingLong((ResultHistory.Entry e)->e.created);
        Comparator<ResultHistory.Entry> cmp=order==1?byDate:order==2?Comparator.comparing(e->e.source.toLowerCase(Locale.ROOT)):order==3?Comparator.comparingLong((ResultHistory.Entry e)->e.bytes()).reversed():byDate.reversed();
        out.sort(cmp.thenComparing(e->e.id));return out;
    }
}
