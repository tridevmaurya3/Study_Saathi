package com.tridev.studysaathi.data.notes;
import android.content.*;
import com.google.firebase.auth.*;
import com.google.firebase.firestore.*;
import com.tridev.studysaathi.ui.ProfileIdentity;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.notes.StudyNotesStore.Note;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/** Explicit encrypted, non-destructive merge on the same verified account and restored student profile. */
public final class StudyNotesCloud {
 private StudyNotesCloud(){}
 public interface Callback{void done(int count);void failed(String reason);}
 public static void sync(Context context,StudentProfileEntity profile,char[] secret,Callback callback){
  FirebaseUser u=FirebaseAuth.getInstance().getCurrentUser();
  if(u==null||!u.isEmailVerified()||!ProfileIdentity.isVerifiedParent(u.getUid())||profile==null||profile.getProfileId()<=0||profile.getCreatedAt()<=0||secret.length<8){Arrays.fill(secret,'\0');callback.failed("Verified parent, restored profile and 8-character passphrase required.");return;}
  String uid=u.getUid(),scope=uid+"/"+profile.getProfileId()+"/"+profile.getCreatedAt();
  Context app=context.getApplicationContext();SharedPreferences owners=app.getSharedPreferences("study_saathi_notes_cloud_owner_v1",0);String ownerKey="profile_"+profile.getProfileId()+"_"+profile.getCreatedAt();String previous=owners.getString(ownerKey,"");
  if(!previous.isEmpty()&&!previous.equals(uid)){Arrays.fill(secret,'\0');callback.failed("This local student profile belongs to a different synced account.");return;}
  // Bind the profile before an upload can occur. Never silently rebind.
  if(!owners.edit().putString(ownerKey,uid).commit()){Arrays.fill(secret,'\0');callback.failed("Local account binding failed.");return;}
  StudyNotesStore store=new StudyNotesStore(app);List<Note> local=store.list(profile.getProfileId(),true);
  try {
   String docId="study_notes_v2_"+hex(MessageDigest.getInstance("SHA-256").digest(scope.getBytes(StandardCharsets.UTF_8))).substring(0,32);
   FirebaseFirestore db=FirebaseFirestore.getInstance();DocumentReference ref=db.collection("users").document(uid).collection("cloud_backups").document(docId);
   db.runTransaction(transaction->{try{
    if(!ProfileIdentity.isVerifiedParent(uid))throw new IllegalStateException("Parent session ended");
    DocumentSnapshot snap=transaction.get(ref);List<Note> remote=new ArrayList<>();
    if(snap.exists()){Blob blob=snap.getBlob("encrypted_notes");if(blob==null)throw new IllegalStateException("Unknown cloud notes format");byte[] plain=StudyNoteVaultCrypto.open(secret,scope,blob.toBytes());try{JSONArray ar=new JSONArray(new String(plain,StandardCharsets.UTF_8));for(int i=0;i<ar.length();i++){Note n=Note.read(ar.getJSONObject(i).toString());if(n.profile!=profile.getProfileId())throw new IllegalStateException("Invalid owner");remote.add(n);}}finally{Arrays.fill(plain,(byte)0);}}
    List<Note> merged=merge(local,remote);JSONArray ar=new JSONArray();
    for(Note n:merged){Note copy=n.copy(); // binary attachments remain local / in separate original-file backup
     ar.put(copy.json());}
    byte[] plaintext=ar.toString().getBytes(StandardCharsets.UTF_8);if(plaintext.length>650*1024){Arrays.fill(plaintext,(byte)0);throw new IllegalStateException("Notes exceed single encrypted sync capacity; use full backup");}
    byte[] encrypted;try{encrypted=StudyNoteVaultCrypto.seal(secret,scope,plaintext);}finally{Arrays.fill(plaintext,(byte)0);}
    Map<String,Object> fields=new HashMap<>();fields.put("format",2);fields.put("encrypted_notes",Blob.fromBytes(encrypted));fields.put("updated",FieldValue.serverTimestamp());transaction.set(ref,fields);
    return merged;
   }catch(Exception e){throw new FirebaseFirestoreException("Encrypted notes transaction failed",FirebaseFirestoreException.Code.ABORTED);}}).addOnCompleteListener(task->{Arrays.fill(secret,'\0');if(!task.isSuccessful()){callback.failed("Encrypted sync not completed. Check network, passphrase and cloud access.");return;}if(!ProfileIdentity.isVerifiedParent(uid)){callback.failed("Parent session ended; local import not performed.");return;}List<Note> merged=merge(store.list(profile.getProfileId(),true),task.getResult());if(!store.importMerged(profile.getProfileId(),merged)){callback.failed("Cloud stored, but local merge could not be saved.");return;}callback.done(merged.size());});
  }catch(Exception e){Arrays.fill(secret,'\0');callback.failed("Cloud sync unavailable.");}
 }
 private static String hex(byte[] x){StringBuilder b=new StringBuilder();for(byte z:x)b.append(String.format(Locale.ROOT,"%02x",z&255));return b.toString();}
 static List<Note> merge(List<Note> a,List<Note> b){Map<String,Note> map=new LinkedHashMap<>();for(Note n:a)map.put(n.id,n);for(Note other:b){Note current=map.get(other.id);if(current==null){map.put(other.id,other);continue;}if(current.json().toString().equals(other.json().toString()))continue;Note newer=other.updated>current.updated?other:current,older=newer==other?current:other;map.put(newer.id,newer);
   if(!older.deleted&&(!older.content.equals(newer.content)||!older.title.equals(newer.title)||newer.deleted)){Note copy=older.copy();copy.id=UUID.nameUUIDFromBytes((older.id+"|"+older.updated+"|"+older.title+"|"+older.content).getBytes(StandardCharsets.UTF_8)).toString();copy.archived=true;copy.shared=false;copy.reminder=0;copy.snoozeUntil=0;copy.title=copy.title+" (Conflict copy)";if(!map.containsKey(copy.id))map.put(copy.id,copy);}
  }return new ArrayList<>(map.values());}
}
