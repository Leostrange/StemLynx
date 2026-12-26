package io.leostrange.uvr;
import org.junit.Test;
import static org.junit.Assert.*;
public class ModelRequirementsTest {
 @Test public void actualAvailableMemoryNotFileSize(){
  assertFalse(ModelRequirements.demucsAvailable((long)(2.7*1073741824d)));
  assertFalse(ModelRequirements.demucsAvailable((long)(3.4*1073741824d)));
  assertFalse(ModelRequirements.demucsAvailable(ModelRequirements.DEMUCS_MIN_AVAILABLE-1));
  assertTrue(ModelRequirements.demucsAvailable(ModelRequirements.DEMUCS_MIN_AVAILABLE));
 }
 @Test public void liteGuardAllowsReportedPhoneRam(){
  assertFalse(ModelRequirements.splitDemucsAvailable(ModelRequirements.SPLIT_DEMUCS_MIN_AVAILABLE-1));
  assertTrue(ModelRequirements.splitDemucsAvailable((long)(2.7*1073741824d)));
  assertTrue(ModelRequirements.splitDemucsAvailable((long)(3.4*1073741824d)));
  assertFalse(ModelRequirements.demucsAvailable((long)(3.4*1073741824d)));
 }
 @Test public void measuredPeaksAndKitScratchSpace(){
  for(ModelCatalog.Item i:ModelCatalog.ITEMS)assertTrue(ModelRequirements.referencePeakKiB(i.modelHash)>0);
  assertEquals(4*(44L+4L*44100)+24L*44100,ModelRequirements.outputBytes(44100,4,true));
  assertEquals(2*(44L+4L*44100),ModelRequirements.outputBytes(44100,2,false));
 }
 @Test public void downloadSpaceReserveAndOverflow(){
  assertEquals(0,ModelRequirements.downloadSpace(0));
  assertEquals(165612636L+16*1024*1024,ModelRequirements.downloadSpace(165612636));
  assertEquals(Long.MAX_VALUE,ModelRequirements.downloadSpace(Long.MAX_VALUE));
 }
}
