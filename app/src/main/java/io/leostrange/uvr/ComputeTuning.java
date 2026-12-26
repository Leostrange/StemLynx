package io.leostrange.uvr;

/** Local, conservative backend learning. Only successful comparable workloads count.
 * CPU first; at most two exploratory XNNPACK runs before requiring a 15% advantage. */
final class ComputeTuning {
    static final int CPU=0,XNNPACK=1,AUTO=2;
    static final long MIN_RAM=3*CpuProfile.GIB,MIN_FRAMES=20*44100L;
    static final class Sample {
        final int cpuCount,xCount; final double cpuRate,xRate; final boolean blocked,pending;
        Sample(int cpuCount,double cpuRate,int xCount,double xRate,boolean blocked,boolean pending){
            this.cpuCount=cpuCount;this.cpuRate=cpuRate;this.xCount=xCount;this.xRate=xRate;this.blocked=blocked;this.pending=pending;
        }
        static Sample empty(){return new Sample(0,0,0,0,false,false);}
        Sample begin(){return new Sample(cpuCount,cpuRate,xCount,xRate,blocked,true);}
        Sample fail(){return new Sample(cpuCount,cpuRate,0,0,true,false);}
        Sample cancel(){return new Sample(cpuCount,cpuRate,xCount,xRate,blocked,false);}
        Sample record(boolean x,double rate){
            if(!Double.isFinite(rate)||rate<=0)return cancel();
            if(x)return new Sample(cpuCount,cpuRate,Math.min(2,xCount+1),average(xCount,xRate,rate),false,false);
            return new Sample(Math.min(2,cpuCount+1),average(cpuCount,cpuRate,rate),xCount,xRate,blocked,false);
        }
        private static double average(int n,double old,double value){return n==0?value:n==1?(old+value)/2:old*.75+value*.25;}
        String encode(){return cpuCount+","+cpuRate+","+xCount+","+xRate+","+blocked+","+pending;}
        static Sample decode(String value){
            try{
                String[] a=value.split(",",-1);if(a.length!=6)return empty();
                int c=Integer.parseInt(a[0]),x=Integer.parseInt(a[2]);double cr=Double.parseDouble(a[1]),xr=Double.parseDouble(a[3]);
                if(c<0||c>2||x<0||x>2||!Double.isFinite(cr)||!Double.isFinite(xr)||(c==0?cr!=0:cr<=0)||(x==0?xr!=0:xr<=0))return empty();
                return new Sample(c,cr,x,xr,Boolean.parseBoolean(a[4]),Boolean.parseBoolean(a[5]));
            }catch(RuntimeException e){return empty();}
        }
    }
    static boolean safe(long ram,boolean lowMemory,int thermal,boolean powerSave,int resource,long frames){
        return ram>=MIN_RAM&&!lowMemory&&thermal>=0&&thermal<2&&!powerSave&&resource==0&&frames>=MIN_FRAMES;
    }
    static boolean choose(int mode,boolean demucs,boolean available,boolean safe,Sample s){
        if(demucs||!available)return false;
        if(mode==XNNPACK)return true;
        if(mode!=AUTO||!safe||s.blocked||s.pending||s.cpuCount<2)return false;
        if(s.xCount<2)return true;
        return s.xRate<=s.cpuRate*.85;
    }
    static String key(String model,int quality,int cleanup,int threads,long frames){
        int bucket=frames<60*44100L?0:frames<180*44100L?1:2;
        return model+":"+quality+":"+cleanup+":"+threads+":"+bucket;
    }
}
