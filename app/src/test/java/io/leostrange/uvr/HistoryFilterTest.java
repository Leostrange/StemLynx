package io.leostrange.uvr;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class HistoryFilterTest{
    private ResultHistory.Entry e(String id,String name,long date,long frames){return new ResultHistory.Entry(id,name,new String[]{"V","I"},frames,date,true,false);}
    @Test public void caseInsensitiveSearch(){
        List<ResultHistory.Entry> list=Arrays.asList(e("1","ЗАПИСЬ",1,1),e("2","other",2,1));
        assertEquals("1",HistoryFilter.apply(list," запись ",0).get(0).id);assertTrue(HistoryFilter.apply(list,"wrong",0).isEmpty());
    }
    @Test public void sortAllModesWithoutMutatingSource(){
        List<ResultHistory.Entry> list=Arrays.asList(e("1","Z",2,1),e("2","A",1,2),e("3","B",3,1));
        assertEquals("3",HistoryFilter.apply(list,"",0).get(0).id);assertEquals("2",HistoryFilter.apply(list,"",1).get(0).id);assertEquals("2",HistoryFilter.apply(list,"",2).get(0).id);assertEquals("2",HistoryFilter.apply(list,"",3).get(0).id);assertEquals("1",list.get(0).id);
    }
}
