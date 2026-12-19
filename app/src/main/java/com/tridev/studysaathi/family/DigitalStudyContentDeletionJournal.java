package com.tridev.studysaathi.family;

import android.database.Cursor;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import java.util.List;

/** Candidate local evidence only. Never infer deletion from missing source rows. */
public final class DigitalStudyContentDeletionJournal {
    private static final String TABLE = "digital_study_content_deletions_v1";
    private static final String CHAPTER = DigitalStudyContentCapture.CHAPTER;
    private static final String CONTENT = DigitalStudyContentCapture.CONTENT;
    private static final String PAGE = DigitalStudyContentCapture.PAGE;
    private static final String TREE = " FROM school_book_chapters h" +
            " JOIN school_books b ON b.book_row_id=h.book_row_id" +
            " JOIN school_subjects t ON t.subject_row_id=b.subject_row_id" +
            " JOIN school_curriculum_profiles c ON c.profile_id=t.profile_id" +
            " JOIN student_profiles s ON s.profile_id=c.profile_id";
    private DigitalStudyContentDeletionJournal() {}

    public static void recordExplicit(SupportSQLiteDatabase db,String target,long id) {
        if (!DigitalStudyIntegrationSession.configured()) return;
        FirebaseUser host;
        try { host=FirebaseAuth.getInstance().getCurrentUser(); }
        catch (IllegalStateException unavailable) { return; }
        if(host!=null) record(db,host.getUid(),target,id);
    }

    static void record(SupportSQLiteDatabase db,String host,String target,long id) {
        if(!db.inTransaction()) throw new IllegalStateException("Requires source transaction");
        if(id<=0)return;
        String predicate;
        switch(target) {
            case "school_curriculum_profiles": predicate="s.profile_id=?"; break;
            case "school_subjects": predicate="t.subject_row_id=?"; break;
            case "school_books": predicate="b.book_row_id=?"; break;
            case CHAPTER: predicate="h.chapter_row_id=?"; break;
            case PAGE: predicate="p.chapter_page_row_id=?"; break;
            default: throw new IllegalArgumentException("Unknown content delete target");
        }
        db.execSQL("CREATE TABLE IF NOT EXISTS "+TABLE+
                " (host_key TEXT NOT NULL, profile_id INTEGER NOT NULL, profile_created INTEGER NOT NULL,"+
                " table_name TEXT NOT NULL,row_id INTEGER NOT NULL,row_created INTEGER NOT NULL,"+
                " parent_row INTEGER NOT NULL,parent_created INTEGER NOT NULL,"+
                " PRIMARY KEY(host_key,profile_id,profile_created,table_name,row_id,row_created,parent_row,parent_created))");
        Object[] args={DigitalStudyDeletionJournal.hostKey(host),id};
        if(!PAGE.equals(target)){
            insert(db,CHAPTER,"h.chapter_row_id","h.created_at","b.book_row_id","b.created_at",TREE,predicate,args);
            insert(db,CONTENT,"d.content_row_id","d.created_at","h.chapter_row_id","h.created_at",
                    TREE+" JOIN school_book_chapter_contents d ON d.chapter_row_id=h.chapter_row_id",predicate,args);
        }
        insert(db,PAGE,"p.chapter_page_row_id","p.created_at","h.chapter_row_id","h.created_at",
                TREE+" JOIN school_book_chapter_pages p ON p.chapter_row_id=h.chapter_row_id",predicate,args);
    }

    private static void insert(SupportSQLiteDatabase db,String table,String row,String created,String parent,
                               String parentCreated,String tree,String predicate,Object[] args){
        db.execSQL("INSERT OR IGNORE INTO "+TABLE+
                " (host_key,profile_id,profile_created,table_name,row_id,row_created,parent_row,parent_created)"+
                " SELECT ?,s.profile_id,s.created_at,'"+table+"',"+row+","+created+","+parent+","+parentCreated+
                tree+" WHERE s.created_at>0 AND "+row+">0 AND "+created+">0 AND "+parent+">0 AND "+
                parentCreated+">0 AND "+predicate,args);
    }

    private static final String PRESENT =
            "EXISTS (SELECT 1"+TREE+" WHERE s.profile_id=j.profile_id AND s.created_at=j.profile_created AND ("+
            "(j.table_name='school_book_chapters' AND h.chapter_row_id=j.row_id AND h.created_at=j.row_created"+
            " AND b.book_row_id=j.parent_row AND b.created_at=j.parent_created) OR "+
            "(h.chapter_row_id=j.parent_row AND h.created_at=j.parent_created AND ("+
            "(j.table_name='school_book_chapter_contents' AND EXISTS (SELECT 1 FROM school_book_chapter_contents d"+
            " WHERE d.chapter_row_id=h.chapter_row_id AND d.content_row_id=j.row_id AND d.created_at=j.row_created)) OR "+
            "(j.table_name='school_book_chapter_pages' AND EXISTS (SELECT 1 FROM school_book_chapter_pages p"+
            " WHERE p.chapter_row_id=h.chapter_row_id AND p.chapter_page_row_id=j.row_id AND p.created_at=j.row_created))))))";

    static boolean visitAbsent(SupportSQLiteDatabase db,String host,long profile,long created,List<?> scopes,
                               DigitalStudyCurriculumDeletionJournal.Visitor visitor){
        if(profile<=0||created<=0||scopes==null||!scopes.contains("curriculum")||!scopes.contains("digital_content"))return false;
        try(Cursor c=db.query("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",new Object[]{TABLE})){
            if(!c.moveToFirst())return false;
        }
        Object[] args={DigitalStudyDeletionJournal.hostKey(host),profile,created};
        String filter="j.host_key=? AND j.profile_id=? AND j.profile_created=?";
        db.beginTransactionNonExclusive();
        try{
            db.execSQL("DELETE FROM "+TABLE+" WHERE rowid IN (SELECT j.rowid FROM "+TABLE+" j WHERE "+
                    filter+" AND "+PRESENT+")",args);
            boolean found=false;
            try(Cursor c=db.query("SELECT table_name,row_id,row_created,parent_row,parent_created FROM "+
                    TABLE+" j WHERE "+filter+" AND NOT "+PRESENT+
                    " ORDER BY CASE table_name WHEN 'school_book_chapters' THEN 1 ELSE 0 END,row_id",args)){
                while(c.moveToNext()){
                    found=true;
                    String table=c.getString(0);
                    if(!visitor.visit(table,DigitalStudyCurriculumCapture.rowKey(c.getLong(1),c.getLong(2)),
                            CHAPTER.equals(table)?DigitalStudyCurriculumCapture.BOOK:CHAPTER,
                            DigitalStudyCurriculumCapture.rowKey(c.getLong(3),c.getLong(4))))return false;
                }
            }
            db.setTransactionSuccessful();
            return found;
        }finally{db.endTransaction();}
    }
}
