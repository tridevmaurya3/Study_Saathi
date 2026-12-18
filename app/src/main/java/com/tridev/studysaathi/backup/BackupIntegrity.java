package com.tridev.studysaathi.backup;
import java.io.*;
import java.security.MessageDigest;
import java.util.Locale;

/** Stream a digest without allocating a second archive in memory or storage. */
public final class BackupIntegrity {
    private BackupIntegrity(){}
    public static String sha256(InputStream input)throws Exception{
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        byte[] buffer=new byte[65536];
        int n;while((n=input.read(buffer))!=-1)digest.update(buffer,0,n);
        StringBuilder hex=new StringBuilder();for(byte b:digest.digest())hex.append(String.format(Locale.US,"%02x",b&255));
        return hex.toString();
    }
    public static String sha256(File file)throws Exception{try(InputStream in=new FileInputStream(file)){return sha256(in);}}
}
