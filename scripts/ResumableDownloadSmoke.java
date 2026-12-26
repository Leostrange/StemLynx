package io.leostrange.uvr;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

/** Run against a caller-supplied pinned model URL with an existing prefix.
 * Uses ordinary HTTPS and the same downloader as Android. */
public final class ResumableDownloadSmoke {
    public static void main(String[] args)throws Exception{
        if(args.length!=5)throw new IllegalArgumentException("mirror source partial-file expected-size SHA-256");
        File f=new File(args[2]);long start=f.length(),max=Long.parseLong(args[3]);
        if(start<=0||start>=max)throw new IllegalArgumentException("Need an existing incomplete prefix");
        long[] first={-1};
        ResumableDownload.download(args[0],args[1],f,max,args[4],new AtomicBoolean(),n->{if(first[0]<0){first[0]=n;System.out.println("first_body_offset="+n);}});
        if(f.length()!=max||!args[4].equals(ModelCatalog.sha256(f)))throw new AssertionError("wrong digest");
        System.out.println("PASS initial="+start+" first_body_offset="+first[0]+" final="+f.length());
    }
}
