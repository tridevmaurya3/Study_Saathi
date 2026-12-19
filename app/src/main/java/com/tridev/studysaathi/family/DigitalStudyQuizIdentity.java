package com.tridev.studysaathi.family;

import android.database.Cursor;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import java.util.UUID;

/** Local provenance for newly completed practice attempts; never backfills legacy rows. */
public final class DigitalStudyQuizIdentity {
    static final String TABLE = "digital_study_quiz_identity_v1";
    private DigitalStudyQuizIdentity() {}

    public static final class Origin {
        private final String hostKey;
        private final long profile, created;
        private Origin(String hostKey,long profile,long created){
            this.hostKey=hostKey;this.profile=profile;this.created=created;
        }
    }

    public static String currentHostKey(){
        if(!DigitalStudyIntegrationSession.configured())return null;
        try {
            FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
            return user==null?null:hostKey(user.getUid());
        } catch(IllegalStateException unavailable){return null;}
    }

    static String hostKey(String uid){
        if(uid==null||uid.isEmpty())throw new IllegalArgumentException("Host required");
        return DigitalStudyTextChunks.digest("digital-quiz-origin-v1:"+uid);
    }

    public static Origin start(String host,long profile,long created){
        if(host==null||!host.matches("[a-f0-9]{64}")||profile<=0||created<=0)return null;
        return new Origin(host,profile,created);
    }

    public static void recordIfCurrent(SupportSQLiteDatabase db,Origin origin,long attempt){
        record(db,origin,currentHostKey(),attempt);
    }

    static boolean record(SupportSQLiteDatabase db,Origin origin,String currentHost,long attempt){
        if(!db.inTransaction())throw new IllegalStateException("Source transaction required");
        if(origin==null||!origin.hostKey.equals(currentHost)||attempt<=0)return false;
        try(Cursor row=db.query("SELECT 1 FROM quiz_attempts q JOIN student_profiles s ON s.profile_id=q.profile_id"+
                " WHERE q.attempt_id=? AND s.profile_id=? AND s.created_at=? AND s.is_active=1 AND q.attempted_at>0",
                new Object[]{attempt,origin.profile,origin.created})){
            if(!row.moveToFirst())return false;
        }
        ensure(db);
        // No replace: unexpected second provenance assignment must fail closed.
        db.execSQL("INSERT INTO "+TABLE+" (attempt_id,host_key,profile_id,profile_created,source_key) VALUES (?,?,?,?,?)",
                new Object[]{attempt,origin.hostKey,origin.profile,origin.created,UUID.randomUUID().toString()});
        return true;
    }

    static boolean exists(SupportSQLiteDatabase db){
        try(Cursor c=db.query("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",new Object[]{TABLE})){
            return c.moveToFirst();
        }
    }

    /** Invalidate evidence even for imported/replaced rows; never infer or recreate it.
     * INSERT triggers cover SQLite REPLACE even with recursive delete triggers disabled.
     */
    private static void ensure(SupportSQLiteDatabase db){
        db.execSQL("CREATE TABLE IF NOT EXISTS "+TABLE+
                " (attempt_id INTEGER PRIMARY KEY NOT NULL,host_key TEXT NOT NULL,profile_id INTEGER NOT NULL,"+
                " profile_created INTEGER NOT NULL,source_key TEXT NOT NULL UNIQUE)");
        db.execSQL("CREATE INDEX IF NOT EXISTS digital_study_quiz_origin_scope ON "+TABLE+
                " (host_key,profile_id,profile_created,attempt_id)");
        invalidate(db,"quiz_attempts","q_insert","INSERT","NEW.attempt_id",null);
        invalidate(db,"quiz_attempts","q_update","UPDATE","OLD.attempt_id","NEW.attempt_id");
        invalidate(db,"quiz_attempts","q_delete","DELETE","OLD.attempt_id",null);
        db.execSQL("CREATE TRIGGER IF NOT EXISTS digital_study_quiz_s_insert AFTER INSERT ON student_profiles BEGIN"+
                " DELETE FROM "+TABLE+" WHERE profile_id=NEW.profile_id; END");
        db.execSQL("CREATE TRIGGER IF NOT EXISTS digital_study_quiz_s_delete AFTER DELETE ON student_profiles BEGIN"+
                " DELETE FROM "+TABLE+" WHERE profile_id=OLD.profile_id; END");
        db.execSQL("CREATE TRIGGER IF NOT EXISTS digital_study_quiz_s_update AFTER UPDATE ON student_profiles"+
                " WHEN OLD.profile_id<>NEW.profile_id OR OLD.created_at<>NEW.created_at BEGIN"+
                " DELETE FROM "+TABLE+" WHERE profile_id IN (OLD.profile_id,NEW.profile_id); END");
    }

    private static void invalidate(SupportSQLiteDatabase db,String table,String name,String event,String id,String other){
        db.execSQL("CREATE TRIGGER IF NOT EXISTS digital_study_quiz_"+name+" AFTER "+event+" ON "+table+
                " BEGIN DELETE FROM "+TABLE+" WHERE attempt_id="+id+
                (other==null?"":" OR attempt_id="+other)+"; END");
    }
}
