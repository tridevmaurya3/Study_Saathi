package com.tridev.studysaathi;
import org.junit.Test;
import static org.junit.Assert.*;
public class LiveDirectoryPilotConfigTest {
 @Test public void approvedHostnameDoesNotActivatePilot(){
  assertEquals("https://family-live-directory-pilot.study-saathi-tridev-ai.workers.dev",LiveDirectoryPilotConfig.ORIGIN);
  assertFalse(LiveDirectoryPilotConfig.ENABLED);
  assertTrue(LiveDirectoryPilotConfig.FAMILY_ID.isEmpty());
  assertFalse(LiveDirectoryPilotConfig.available());
  assertFalse(LiveDirectoryProtocol.liveAvailable());
 }
}
