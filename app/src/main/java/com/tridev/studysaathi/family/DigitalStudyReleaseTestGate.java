package com.tridev.studysaathi.family;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/** Build opt-in is deliberately local; this check does not replace server authorization. */
final class DigitalStudyReleaseTestGate {
    private DigitalStudyReleaseTestGate(){}
    static boolean permits(boolean debug,boolean enabled,boolean releaseOptIn,String project,
                           String testerDigest,String email,boolean verifiedGoogle){
        if(!enabled)return false;
        if(debug)return true;
        if(!releaseOptIn||!"study-saathi-family-connect".equals(project)||!verifiedGoogle||
                testerDigest==null||!testerDigest.matches("[a-f0-9]{64}")||email==null||email.trim().isEmpty())return false;
        try{
            byte[] bytes=MessageDigest.getInstance("SHA-256").digest(email.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex=new StringBuilder(64);
            for(byte b:bytes)hex.append(String.format(Locale.ROOT,"%02x",b&255));
            return MessageDigest.isEqual(hex.toString().getBytes(StandardCharsets.US_ASCII),testerDigest.getBytes(StandardCharsets.US_ASCII));
        }catch(Exception error){return false;}
    }
}
