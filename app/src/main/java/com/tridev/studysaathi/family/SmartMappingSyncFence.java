package com.tridev.studysaathi.family;
/** Local opt-in and mapping generation fence. Server remains authoritative. */
final class SmartMappingSyncFence {
    private SmartMappingSyncFence(){}
    static boolean matches(String host,String shared,String student,long generation,
                           String currentHost,String currentShared,String currentStudent,long currentGeneration,
                           boolean current,boolean optedIn,boolean stopped){
        return current&&optedIn&&!stopped&&host!=null&&!host.isEmpty()&&shared!=null&&!shared.isEmpty()
            &&student!=null&&student.matches("[a-f0-9]{32}")&&generation>0&&generation<=9007199254740991L
            &&host.equals(currentHost)&&shared.equals(currentShared)&&student.equals(currentStudent)&&generation==currentGeneration;
    }
}
