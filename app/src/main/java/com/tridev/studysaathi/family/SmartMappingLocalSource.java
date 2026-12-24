package com.tridev.studysaathi.family;

import android.content.Context;
import android.database.Cursor;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import com.tridev.studysaathi.SmartMappingTransport;
import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.json.*;

/** New, separate opaque student namespace. Never replaces an old pairing pointer. */
public final class SmartMappingLocalSource {
    private SmartMappingLocalSource(){}
    private static SupportSQLiteDatabase db(Context c){return StudySaathiDatabase.getInstance(c).getOpenHelper().getReadableDatabase();}
    public static final class Student {
        public final long id,created;public final String name,grade,board;
        Student(long i,long c,String n,String g,String b){id=i;created=c;name=n;grade=g;board=b;}
        public String label(){return name+" · "+grade;}
    }
    public static List<Student> students(Context c){
        List<Student> result=new ArrayList<>();
        try(Cursor r=db(c).query("SELECT profile_id,created_at,student_name,student_class,education_board FROM student_profiles WHERE is_active=1 ORDER BY student_name")){
            while(r.moveToNext()){if(result.size()>=1000)throw new IllegalStateException("Too many profiles");if(r.getLong(0)>0&&r.getLong(1)>0)result.add(new Student(r.getLong(0),r.getLong(1),r.getString(2),r.getString(3),r.getString(4)));}
        }return result;
    }
    private static Student exact(Context c,long id,long created){
        Student match=null;for(Student s:students(c))if(s.id==id&&s.created==created){if(match!=null)throw new IllegalStateException();match=s;}
        if(match==null)throw new IllegalStateException("Student unavailable");return match;
    }
    private static String namespace(FirebaseApp app,String uid){return "smart-member-mapping-v1:"+app.getOptions().getProjectId()+":"+uid;}
    public static String known(Context c,FirebaseApp app,String uid,long id,long created){
        exact(c,id,created);return new DigitalStudyIdentityStore(c).knownStudentId(namespace(app,uid),id,created);
    }
    public static String prepareStudent(Context c,FirebaseApp app,SmartMappingTransport transport,Student s){
        if(!transport.current())throw new IllegalStateException();exact(c,s.id,s.created);
        return new DigitalStudyIdentityStore(c).studentId(namespace(app,transport.sharedUid()),s.id,s.created);
    }
    public static String prepareLink(FirebaseApp app,SmartMappingTransport transport,String student,List<String> scopes)throws Exception{
        if(!transport.current()||!DigitalStudyPairingRepository.validId(student)||scopes.isEmpty()||scopes.size()>2||
          new HashSet<>(scopes).size()!=scopes.size()||!Arrays.asList("profile","progress").containsAll(scopes))throw new IllegalStateException();
        String uid=transport.sharedUid(),code=DigitalStudyPairingRepository.newOpaqueId();
        FirebaseFirestore db=FirebaseFirestore.getInstance(app);
        DocumentReference pointer=db.collection("digital_study_owners_v1").document(uid).collection("students").document(student).collection("access").document(uid);
        DocumentReference link=db.collection("digital_study_links_v1").document(code);
        return Tasks.await(db.runTransaction(tx->{
            if(!transport.current())throw new IllegalStateException();
            DocumentSnapshot old=tx.get(pointer);
            if(old.exists()){
                String prior=old.getString("link_code");if(!DigitalStudyPairingRepository.validId(prior))throw new IllegalStateException();
                DocumentSnapshot existing=tx.get(db.collection("digital_study_links_v1").document(prior));
                Object raw=existing.get("scopes");
                if(!existing.exists()||!"active".equals(existing.getString("status"))||!"same_account".equals(existing.getString("connection_mode"))||
                 !uid.equals(existing.getString("owner_uid"))||!uid.equals(existing.getString("recipient_uid"))||
                 !student.equals(existing.getString("student_id"))||!(raw instanceof List)||!((List<?>)raw).containsAll(scopes))throw new IllegalStateException();
                return prior; // Never overwrite existing pointer, even on scope mismatch.
            }
            Map<String,Object> data=new HashMap<>();
            data.put("owner_uid",uid);data.put("recipient_uid",uid);data.put("student_id",student);data.put("connection_mode","same_account");
            data.put("scopes",new ArrayList<>(scopes));data.put("status","active");data.put("created_at",FieldValue.serverTimestamp());
            data.put("updated_at",FieldValue.serverTimestamp());data.put("expires_at",FieldValue.serverTimestamp());
            Map<String,Object> access=new HashMap<>();access.put("link_code",code);access.put("updated_at",FieldValue.serverTimestamp());
            if(!transport.current())throw new IllegalStateException();tx.set(link,data);tx.set(pointer,access);return code;
        }),25,TimeUnit.SECONDS);
    }
    public static JSONObject snapshot(Context c,long id,long created,JSONArray scopes)throws Exception{
        JSONObject result=new JSONObject();Set<String> allowed=new HashSet<>();for(int i=0;i<scopes.length();i++)allowed.add(scopes.getString(i));
        if(allowed.isEmpty()||allowed.size()!=scopes.length()||!Arrays.asList("profile","progress").containsAll(allowed))throw new IllegalStateException();
        SupportSQLiteDatabase db=db(c);
        // Read transaction obtains a consistent snapshot, never edits source or backup tables.
        db.beginTransactionNonExclusive();
        try{
            try(Cursor r=db.query("SELECT student_name,student_class,education_board FROM student_profiles WHERE profile_id=? AND created_at=? AND is_active=1",new Object[]{id,created})){
                if(!r.moveToFirst())throw new IllegalStateException();
                if(allowed.contains("profile"))result.put("profile",new JSONObject().put("name",r.getString(0)).put("grade",r.getString(1)).put("board",r.getString(2)));
                if(r.moveToNext())throw new IllegalStateException();
            }
            if(allowed.contains("progress"))try(Cursor r=db.query("SELECT COUNT(*),COALESCE(SUM(CASE WHEN is_completed=1 THEN 1 ELSE 0 END),0) FROM lesson_progress WHERE profile_id=?",new Object[]{id})){
                if(!r.moveToFirst())throw new IllegalStateException();result.put("progress",new JSONObject().put("total",r.getLong(0)).put("completed",r.getLong(1)));
            }
            db.setTransactionSuccessful();return result;
        }finally{db.endTransaction();}
    }
}
