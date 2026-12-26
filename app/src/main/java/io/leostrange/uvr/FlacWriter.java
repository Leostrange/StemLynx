package io.leostrange.uvr;

import java.io.*;

/** Streaming FLAC (RFC 9639), 44.1 kHz/16-bit stereo, fixed prediction + Rice or verbatim. */
final class FlacWriter implements MixRenderer.PcmSink {
    private final OutputStream output;
    private static final int BLOCK=MixRenderer.BLOCK;
    private final int[] channel=new int[BLOCK];
    private long total,done;private int frame;
    FlacWriter(OutputStream output){this.output=output;}
    public void begin(long frames)throws IOException{
        if(frames<=0||frames>0xfffffffffL)throw new IOException("Недопустимая длина FLAC");
        total=frames;
        DataOutputStream out=new DataOutputStream(output);
        out.writeBytes("fLaC");out.writeInt(0x80000022);out.writeShort(BLOCK);out.writeShort(BLOCK);
        out.write(new byte[6]); // min/max compressed frame sizes unknown for streaming output
        out.writeLong((44100L<<44)|(1L<<41)|(15L<<36)|frames);
        out.write(new byte[16]); // MD5 unknown, allowed by the FLAC format
    }
    public void write(short[] pcm,int samples)throws IOException{
        int n=samples/2;if(samples%2!=0||n<=0||n>BLOCK||done+n>total||n!=BLOCK&&done+n!=total)throw new IOException("Некорректный блок FLAC");
        Bytes b=new Bytes();
        b.write(0xff);b.write(0xf8);b.write(0x70);b.write(0x18);
        utf8(b,frame);b.write((n-1)>>>8);b.write(n-1);
        b.write(crc8(b.buf(),b.size()));
        Bits bits=new Bits(b);
        for(int c=0;c<2;c++){
            for(int i=0;i<n;i++)channel[i]=pcm[2*i+c];
            subframe(bits,n);
        }
        bits.align();int crc=crc16(b.buf(),b.size());b.write(crc>>>8);b.write(crc);b.writeTo(output);
        done+=n;frame++;
    }
    public void finish()throws IOException{if(done!=total)throw new IOException("Неполный FLAC");output.flush();}
    private void subframe(Bits bits,int n){
        boolean constant=true;for(int i=1;i<n;i++)if(channel[i]!=channel[0]){constant=false;break;}
        if(constant){bits.put(0,8);bits.put(channel[0],16);return;}
        long best=8L+n*16L;int order=-1,param=0;
        long[] costs=new long[15];
        for(int p=0;p<=4&&p<n;p++){
            java.util.Arrays.fill(costs,0);
            for(int i=p;i<n;i++){
                int r=channel[i]-predict(i,p),u=r>=0?r*2:-r*2-1;
                for(int k=0;k<15;k++)costs[k]+=(u>>>k)+1+k;
            }
            for(int k=0;k<15;k++){long cost=8L+p*16L+10+costs[k];if(cost<best){best=cost;order=p;param=k;}}
        }
        if(order<0){bits.put(2,8);for(int i=0;i<n;i++)bits.put(channel[i],16);return;}
        bits.put((8+order)<<1,8);
        for(int i=0;i<order;i++)bits.put(channel[i],16);
        bits.put(0,2);bits.put(0,4);bits.put(param,4);
        for(int i=order;i<n;i++){
            int r=channel[i]-predict(i,order),u=r>=0?r*2:-r*2-1;
            bits.zeros(u>>>param);bits.put(1,1);bits.put(u,param);
        }
    }
    private int predict(int i,int p){
        switch(p){case 0:return 0;case 1:return channel[i-1];case 2:return 2*channel[i-1]-channel[i-2];case 3:return 3*channel[i-1]-3*channel[i-2]+channel[i-3];default:return 4*channel[i-1]-6*channel[i-2]+4*channel[i-3]-channel[i-4];}
    }
    private static void utf8(Bytes out,int number){
        if(number<128){out.write(number);return;}
        int n=2;while(number>=(1<<(5*n+1)))n++;
        out.write((0xff<<(8-n))|(number>>>(6*(n-1))));
        for(int i=n-2;i>=0;i--)out.write(0x80|((number>>>(6*i))&63));
    }
    static int crc8(byte[] data,int len){int crc=0;for(int i=0;i<len;i++){crc^=data[i]&255;for(int j=0;j<8;j++)crc=(crc&128)!=0?((crc<<1)^7)&255:(crc<<1)&255;}return crc;}
    static int crc16(byte[] data,int len){int crc=0;for(int i=0;i<len;i++){crc^=(data[i]&255)<<8;for(int j=0;j<8;j++)crc=(crc&32768)!=0?((crc<<1)^0x8005)&65535:(crc<<1)&65535;}return crc;}
    private static final class Bytes extends ByteArrayOutputStream{Bytes(){super(BLOCK*4+32);}byte[] buf(){return buf;}}
    private static final class Bits{
        final Bytes out;int next,used;Bits(Bytes out){this.out=out;}
        void put(int value,int n){for(int i=n-1;i>=0;i--){next=next<<1|((value>>>i)&1);if(++used==8){out.write(next);used=next=0;}}}
        void zeros(int n){while(n>=8){put(0,8);n-=8;}put(0,n);}
        void align(){if(used>0)put(0,8-used);}
    }
}
