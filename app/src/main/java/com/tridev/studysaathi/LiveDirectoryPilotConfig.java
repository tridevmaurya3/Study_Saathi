package com.tridev.studysaathi;
/** Deliberate compile-time gates. Changing a Gradle or worker variable cannot activate. */
final class LiveDirectoryPilotConfig {
 static final boolean ENABLED=false;
 static final String FAMILY_ID="";
 // Hostname approved for preparation only; no live family or activation configured.
 static final String ORIGIN="https://family-live-directory-pilot.study-saathi-tridev-ai.workers.dev";
 private LiveDirectoryPilotConfig(){}
 static boolean available(){return ENABLED&&!FAMILY_ID.isEmpty()&&!ORIGIN.isEmpty();}
}
