package io.leostrange.uvr;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;
public class ModelDownloadStoreTest {
    @Rule public TemporaryFolder tmp=new TemporaryFolder();
    private File file(File dir,String name,long modified)throws Exception{File f=new File(dir,name);Files.write(f.toPath(),new byte[]{1,2,3});assertTrue(f.setLastModified(modified));return f;}
    @Test public void cleanupOnlyOldModelStagingNeverActiveOrOtherFiles()throws Exception{
        File cache=tmp.newFolder(),demucs=tmp.newFolder(),lite=tmp.newFolder();
        long now=System.currentTimeMillis(),old=now-2*ModelDownloadStore.DAY;
        File a=file(cache,"model-123.part",old),b=file(demucs,"htdemucs-123.part",old),c=file(lite,"htdemucs-lite-123.part",old);
        File active=file(cache,"custom-mdx-456.part",old);file(cache,"custom-mdx-123.part",now);
        File installed=file(demucs,"htdemucs_fp16weights.onnx",old);file(cache,"update-123.part",old);file(cache,"data.part",old);
        Files.createSymbolicLink(new File(cache,"model-999.part").toPath(),installed.toPath());
        List<File> allowed=ModelDownloadStore.obsolete(cache,demucs,lite,now,Collections.singleton(active.getAbsolutePath()));
        assertEquals(new HashSet<>(Arrays.asList(a,b,c)),new HashSet<>(allowed));assertEquals(9,ModelDownloadStore.bytes(allowed));
        for(File f:allowed)assertTrue(f.delete());assertTrue(active.exists());assertTrue(installed.exists());
    }
    @Test public void partialStorageUsesExactHashNamesAndRemainingBytes()throws Exception{
        File d=tmp.newFolder();long now=System.currentTimeMillis();
        String h="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        File a=file(d,h+".part",now);file(d,"model-123.part",now);file(d,h+".onnx",now);
        assertEquals(Collections.singletonList(a),ModelDownloadStore.partials(d));
        assertEquals(7,ResumableDownload.remaining(a,10));assertEquals(2,ResumableDownload.remaining(a,2));assertEquals(3,ModelDownloadStore.bytes(ModelDownloadStore.partials(d)));
    }
}
