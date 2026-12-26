package io.leostrange.uvr;

import java.io.IOException;
import java.nio.*;
import java.util.*;

/** Fixed-lifetime arena. A stage output reuses a dead slot, never live inputs.
 * The first pass assigns each stage/key a stable slot for all later windows. */
final class TensorArena implements AutoCloseable {
    private static final class Slot {
        final ByteBuffer data;boolean used;Slot(int bytes){data=ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());}
    }
    private static final class Assignment {final Slot slot;final int bytes;Assignment(Slot slot,int bytes){this.slot=slot;this.bytes=bytes;}}
    static final class Lease implements AutoCloseable{
        private final TensorArena owner;private final Slot slot;final ByteBuffer data;private boolean closed;
        Lease(TensorArena owner,Slot slot,int bytes){this.owner=owner;this.slot=slot;ByteBuffer b=slot.data.duplicate();b.clear();b.limit(bytes);this.data=b.slice().order(ByteOrder.nativeOrder());}
        @Override public void close(){if(!closed){closed=true;owner.release(slot);}}
    }
    private final long limit;private long allocated,live,peakLive;
    private final List<Slot> slots=new ArrayList<>();private final Map<String,Assignment> assignments=new HashMap<>();
    private boolean closed;
    TensorArena(long limit){if(limit<=0)throw new IllegalArgumentException("Invalid arena limit");this.limit=limit;}
    Lease acquire(String key,int bytes)throws IOException{
        if(closed||key==null||bytes<=0||bytes>limit)throw new IOException("Некорректный буфер Lite");
        Assignment known=assignments.get(key);Slot slot=null;
        if(known!=null){if(known.bytes!=bytes||known.slot.used)throw new IOException("Изменился план тензоров Lite");slot=known.slot;}
        else {
            for(Slot candidate:slots)if(!candidate.used&&candidate.data.capacity()>=bytes&&(slot==null||candidate.data.capacity()<slot.data.capacity()))slot=candidate;
            if(slot==null){
                if(bytes>limit-allocated)throw new IOException("Слишком большие промежуточные тензоры Lite");
                slot=new Slot(bytes);slots.add(slot);allocated+=bytes;
            }
            assignments.put(key,new Assignment(slot,bytes));
        }
        slot.used=true;live+=slot.data.capacity();peakLive=Math.max(peakLive,live);return new Lease(this,slot,bytes);
    }
    private void release(Slot slot){if(slot.used){slot.used=false;live-=slot.data.capacity();}}
    long allocated(){return allocated;}
    long peakLive(){return peakLive;}
    @Override public void close(){closed=true;assignments.clear();slots.clear();allocated=live=0;}
}
