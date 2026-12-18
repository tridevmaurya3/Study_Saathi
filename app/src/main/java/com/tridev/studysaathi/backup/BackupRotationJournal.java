package com.tridev.studysaathi.backup;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Set;

/** Device-only journal, separate from backed-up preferences. Never infer ownership from filenames. */
final class BackupRotationJournal {
    private final SharedPreferences prefs;
    BackupRotationJournal(Context c,String destination,String uid,String accountOrFolder)throws Exception{
        String scope=scopeKey(destination,uid,accountOrFolder);
        prefs=c.getSharedPreferences("backup_rotation_device_"+scope,Context.MODE_PRIVATE);
    }
    static String scopeKey(String destination,String uid,String accountOrFolder)throws Exception{
        byte[] value=(destination+"\n"+uid+"\n"+accountOrFolder).getBytes(StandardCharsets.UTF_8);
        return hex(MessageDigest.getInstance("SHA-256").digest(value));
    }
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(java.util.Locale.US,"%02x",v&255));return s.toString();}
    String current(){return prefs.getString("verified_current","");}
    Set<String> pending(){return new HashSet<>(prefs.getStringSet("pending_delete",java.util.Collections.emptySet()));}
    void adoptPrevious(String previous)throws IOException{
        if(current().isEmpty()&&previous!=null&&!previous.isEmpty()&&!prefs.edit().putString("verified_current",previous).commit())
            throw new IOException("Cannot save previous backup reference");
    }
    void publishVerified(String successor)throws IOException{
        Set<String> pending=BackupReplacementPolicy.pendingAfterVerified(current(),pending(),successor);
        if(!prefs.edit().putString("verified_current",successor).putStringSet("pending_delete",pending).commit())
            throw new IOException("Cannot durably publish verified backup; previous backup retained");
    }
    boolean mayDelete(String successor,String candidate){return successor.equals(current())&&BackupReplacementPolicy.mayDelete(current(),candidate,pending());}
    void acknowledgeDeletion(String candidate)throws IOException{
        Set<String> pending=pending();pending.remove(candidate);
        if(!prefs.edit().putStringSet("pending_delete",pending).commit())throw new IOException("Cleanup journal not saved");
    }
}
