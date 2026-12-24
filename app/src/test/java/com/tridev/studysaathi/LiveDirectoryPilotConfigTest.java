package com.tridev.studysaathi;
import com.tridev.studysaathi.BuildConfig;
import org.junit.Test;
import static org.junit.Assert.*;
public class LiveDirectoryPilotConfigTest {
 @Test public void buildVariantScopeIsExplicit(){
  if (BuildConfig.DEBUG || !BuildConfig.DIGITAL_STUDY_LIVE_PILOT_ENABLED) {
   assertFalse(LiveDirectoryPilotConfig.available());
   assertEquals("",LiveDirectoryPilotConfig.FAMILY_ID);
   assertEquals("",LiveDirectoryPilotConfig.SHARED_UID);
  } else {
   assertTrue(LiveDirectoryPilotConfig.available());
   assertTrue(LiveDirectoryPilotConfig.permitsShared(LiveDirectoryPilotConfig.SHARED_UID));
  }
  assertFalse(LiveDirectoryPilotConfig.permitsShared(""));
 }
 @Test public void smartMappingUsesOnlyPrivatePilotScope(){
  assertEquals(LiveDirectoryPilotConfig.available(),SmartMappingTransport.ENABLED);
  if(BuildConfig.DEBUG || !BuildConfig.DIGITAL_STUDY_LIVE_PILOT_ENABLED)
   assertFalse(SmartMappingTransport.ENABLED);
 }
 @Test public void completeScopeRequired(){
  assertTrue(LiveDirectoryPilotConfig.eligible(true,"example-family","example-shared"));
  assertFalse(LiveDirectoryPilotConfig.eligible(false,"example-family","example-shared"));
  for(String bad:new String[]{"","a/b","a.b","../x","a b","x\n",null,"a".repeat(129)}){
   assertFalse(LiveDirectoryPilotConfig.eligible(true,bad,"example-shared"));
   assertFalse(LiveDirectoryPilotConfig.eligible(true,"example-family",bad));
  }
 }
 @Test public void accountMatchIsExact(){
  assertTrue(LiveDirectoryPilotConfig.matches("example-shared","example-shared"));
  assertFalse(LiveDirectoryPilotConfig.matches("example-shared","EXAMPLE-SHARED"));
  assertFalse(LiveDirectoryPilotConfig.matches("example-shared",null));
  assertFalse(LiveDirectoryPilotConfig.matches("",""));
 }
}
