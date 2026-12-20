package com.tridev.studysaathi.family;

import android.database.Cursor;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import java.util.List;

/** Transaction-bound approval withdrawal evidence, never inferred from missing
 * content or from an old restored draft. Contains only local opaque identity
 * inputs; excluded from the existing backup table allowlist. */
public final class DigitalStudyApprovalWithdrawalJournal {
    static final String TABLE="digital_study_approval_withdrawals_v1";
    private static final String TREE=" FROM school_book_chapter_contents d"
            +" JOIN school_book_chapters h ON h.chapter_row_id=d.chapter_row_id"
            +" JOIN school_books b ON b.book_row_id=h.book_row_id"
            +" JOIN school_subjects t ON t.subject_row_id=b.subject_row_id"
            +" JOIN school_curriculum_profiles c ON c.profile_id=t.profile_id"
            +" JOIN student_profiles s ON s.profile_id=c.profile_id";
    static final String CREATE="CREATE TABLE IF NOT EXISTS "+TABLE
            +" (host_key TEXT NOT NULL,profile_id INTEGER NOT NULL,profile_created INTEGER NOT NULL,"
            +" row_id INTEGER NOT NULL,row_created INTEGER NOT NULL,parent_row INTEGER NOT NULL,parent_created INTEGER NOT NULL,"
            +" PRIMARY KEY(host_key,profile_id,profile_created,row_id,row_created,parent_row,parent_created))";
    static final String RECORD="INSERT OR IGNORE INTO "+TABLE
            +" (host_key,profile_id,profile_created,row_id,row_created,parent_row,parent_created)"
            +" SELECT ?,s.profile_id,s.created_at,d.content_row_id,d.created_at,h.chapter_row_id,h.created_at"
            +TREE+" WHERE h.chapter_row_id=? AND s.profile_id>0 AND s.created_at>0 AND h.created_at>0 AND d.content_row_id>0 AND d.created_at>0"
            +DigitalStudyContentCapture.APPROVED_CONTENT;
    private static final String MATCH=" s.profile_id=j.profile_id AND s.created_at=j.profile_created"
            +" AND h.chapter_row_id=j.parent_row AND h.created_at=j.parent_created"
            +" AND d.content_row_id=j.row_id AND d.created_at=j.row_created";
    static final String WITHDRAWN="SELECT j.row_id,j.row_created,j.parent_row,j.parent_created FROM "+TABLE+" j"
            +" WHERE j.host_key=? AND j.profile_id=? AND j.profile_created=?"
            +" AND EXISTS (SELECT 1"+TREE+" WHERE"+MATCH
            +" AND (d.parent_approved=0 OR d.review_status IN ('DRAFT','PROCESSING','PENDING_REVIEW','REJECTED','FAILED')))"
            +" ORDER BY j.row_id,j.row_created";
    static final String CLEAR_REAPPROVED="DELETE FROM "+TABLE+" WHERE rowid IN (SELECT j.rowid FROM "+TABLE+" j"
            +" WHERE j.host_key=? AND j.profile_id=? AND j.profile_created=?"
            +" AND EXISTS (SELECT 1"+TREE+" WHERE"+MATCH+DigitalStudyContentCapture.APPROVED_CONTENT+"))";
    private DigitalStudyApprovalWithdrawalJournal(){}

    /** Called before an explicit local transition out of approval, inside its
     * Room transaction. On rollback the evidence is rolled back too. */
    public static void beforeWithdrawal(SupportSQLiteDatabase db,long chapter){
        if(!DigitalStudyIntegrationSession.configured())return;
        FirebaseUser host;
        try{host=FirebaseAuth.getInstance().getCurrentUser();}
        catch(IllegalStateException unavailable){return;}
        if(host!=null)record(db,host.getUid(),chapter);
    }
    static void record(SupportSQLiteDatabase db,String host,long chapter){
        if(!db.inTransaction())throw new IllegalStateException("Requires source transaction");
        if(chapter<=0)return;
        db.execSQL(CREATE);
        db.execSQL(RECORD,new Object[]{DigitalStudyDeletionJournal.hostKey(host),chapter});
    }
    /** Retire evidence on the successful explicit reapproval, in the same
     * transaction, even if a worker never observed the approved state. */
    public static void afterReapproval(SupportSQLiteDatabase db,long chapter){
        if(!DigitalStudyIntegrationSession.configured())return;
        FirebaseUser host;
        try{host=FirebaseAuth.getInstance().getCurrentUser();}
        catch(IllegalStateException unavailable){return;}
        if(host!=null)clearChapter(db,host.getUid(),chapter);
    }
    static final String CLEAR_CHAPTER="DELETE FROM "+TABLE+" WHERE rowid IN (SELECT j.rowid FROM "+TABLE+" j"
            +" WHERE j.host_key=? AND j.parent_row=? AND EXISTS (SELECT 1"+TREE+" WHERE"+MATCH
            +DigitalStudyContentCapture.APPROVED_CONTENT+"))";
    static void clearChapter(SupportSQLiteDatabase db,String host,long chapter){
        if(!db.inTransaction())throw new IllegalStateException("Requires source transaction");
        if(chapter>0&&exists(db))db.execSQL(CLEAR_CHAPTER,new Object[]{DigitalStudyDeletionJournal.hostKey(host),chapter});
    }
    private static boolean exists(SupportSQLiteDatabase db){
        try(Cursor c=db.query("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",new Object[]{TABLE})){
            return c.moveToFirst();
        }
    }
    static boolean visitWithdrawn(SupportSQLiteDatabase db,String host,long profile,long created,List<?> scopes,
                                   DigitalStudyCurriculumDeletionJournal.Visitor visitor){
        if(profile<=0||created<=0||scopes==null||!scopes.contains("curriculum")||!scopes.contains("digital_content"))return false;
        if(!db.inTransaction())throw new IllegalStateException("Requires source transaction");
        if(!exists(db))return true;
        Object[] args={DigitalStudyDeletionJournal.hostKey(host),profile,created};
        db.execSQL(CLEAR_REAPPROVED,args);
        try(Cursor c=db.query(WITHDRAWN,args)){
            while(c.moveToNext()){
                if(!visitor.visit(DigitalStudyContentCapture.CONTENT,
                        DigitalStudyCurriculumCapture.rowKey(c.getLong(0),c.getLong(1)),DigitalStudyContentCapture.CHAPTER,
                        DigitalStudyCurriculumCapture.rowKey(c.getLong(2),c.getLong(3))))return false;
            }
        }
        return true;
    }
}
