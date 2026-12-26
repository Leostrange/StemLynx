package io.leostrange.uvr;

import java.io.*;
import java.nio.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

/** Bounded conversion of interleaved little-endian float PCM into a planar window. */
final class MdxPcmReader {
    static final int BLOCK_FRAMES=8192;
    private final byte[] bytes=new byte[BLOCK_FRAMES*8];
    private final ByteBuffer input=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    void read(RandomAccessFile source,long from,int count,int offset,float[][] mix,AtomicBoolean stop)throws IOException{
        if(from<0||count<0||offset<0||offset+count>mix[0].length||mix[0].length!=mix[1].length)throw new IllegalArgumentException("Invalid PCM window");
        Arrays.fill(mix[0],0);Arrays.fill(mix[1],0);
        if(count==0)return;
        source.seek(from*8);
        for(int pos=0;pos<count;){
            AudioDecode.check(stop);int n=Math.min(BLOCK_FRAMES,count-pos),base=offset+pos;
            source.readFully(bytes,0,n*8);input.clear();input.limit(n*8);
            for(int i=0;i<n;i++){mix[0][base+i]=input.getFloat();mix[1][base+i]=input.getFloat();}
            pos+=n;
        }
    }
}
