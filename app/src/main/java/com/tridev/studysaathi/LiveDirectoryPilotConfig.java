package com.tridev.studysaathi;

import com.tridev.studysaathi.BuildConfig;

/** Private release opt-in; the Worker and server Rules remain authoritative. */
final class LiveDirectoryPilotConfig {
 static final boolean ENABLED=!BuildConfig.DEBUG&&BuildConfig.DIGITAL_STUDY_LIVE_PILOT_ENABLED;
 static final String FAMILY_ID=BuildConfig.DIGITAL_STUDY_LIVE_PILOT_FAMILY_ID;
 static final String SHARED_UID=BuildConfig.DIGITAL_STUDY_LIVE_PILOT_SHARED_UID;
 static final String ORIGIN="https://family-live-directory-pilot.study-saathi-tridev-ai.workers.dev";
 private LiveDirectoryPilotConfig(){}
 static boolean validId(String value){return value!=null&&value.matches("[A-Za-z0-9_-]{1,128}");}
 static boolean eligible(boolean enabled,String family,String shared){
  return enabled&&validId(family)&&validId(shared);
 }
 static boolean available(){return eligible(ENABLED,FAMILY_ID,SHARED_UID);}
 static boolean matches(String expected,String actual){return validId(expected)&&expected.equals(actual);}
 static boolean permitsShared(String uid){return available()&&matches(SHARED_UID,uid);}
}
