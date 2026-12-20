package com.tridev.studysaathi.family;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.JSONObject;
import java.io.File;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;

/** Durable, private, device-local FIFO of immutable projected changes.
 * Independent of Room and legacy backup/sync; never automatically activated.
 * Invoke from a background thread. No original files, paths or raw rows are stored.
 */
public final class DigitalStudyOutbox extends SQLiteOpenHelper {
    private static final String TABLE = "digital_outbox";
    private static final Object LOCK = new Object();
    private static final String RECORD = "project=? AND owner=? AND student=? AND record_id=?";
    public DigitalStudyOutbox(Context context) {
        this(context, new File(context.getNoBackupFilesDir(), "digital_study_outbox_v1.db"));
    }
    DigitalStudyOutbox(Context context, File file) {
        super(context.getApplicationContext(), file.getAbsolutePath(), null, 3);
    }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE digital_outbox (seq INTEGER PRIMARY KEY AUTOINCREMENT, project TEXT NOT NULL, owner TEXT NOT NULL, link TEXT NOT NULL, student TEXT NOT NULL, record_id TEXT NOT NULL, parent_id TEXT NOT NULL, table_name TEXT NOT NULL, payload TEXT NOT NULL, deleted INTEGER NOT NULL, expected INTEGER NOT NULL, failures INTEGER NOT NULL DEFAULT 0, retry_at INTEGER NOT NULL DEFAULT 0, blocked INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX digital_outbox_record ON digital_outbox(project,owner,student,record_id,seq)");
        createReceipts(db);
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion==1 && newVersion==3) {createReceipts(db);return;}
        if (oldVersion==2 && newVersion==3) {
            // Legacy receipts retain their revision/hash; hierarchy metadata was not
            // recorded previously, so never fabricate a parent for an old receipt.
            db.execSQL("ALTER TABLE digital_receipts ADD COLUMN table_name TEXT");
            db.execSQL("ALTER TABLE digital_receipts ADD COLUMN parent_id TEXT");
            return;
        }
        throw new IllegalStateException("Outbox migration required");
    }
    private static void createReceipts(SQLiteDatabase db){
        db.execSQL("CREATE TABLE IF NOT EXISTS digital_receipts (project TEXT NOT NULL, owner TEXT NOT NULL, student TEXT NOT NULL, record_id TEXT NOT NULL, link TEXT NOT NULL, revision INTEGER NOT NULL, hash TEXT NOT NULL, sent_at INTEGER NOT NULL, table_name TEXT, parent_id TEXT, PRIMARY KEY(project,owner,student,record_id))");
    }
    private static final class Receipt {
        final long revision;
        final String hash, table, parent;
        Receipt(Cursor c) {
            revision=c.getLong(0);hash=c.getString(1);table=c.getString(2);parent=c.getString(3);
        }
        void requireMapping(String expectedTable,String expectedParent) {
            if (table==null && parent==null) {
                // Only the original profile/progress pilot was active before v3.
                // Its IDs are separately mapped by table and both are root records.
                if (expectedParent.isEmpty() && ("student_profiles".equals(expectedTable)
                        || "lesson_progress".equals(expectedTable))) return;
                throw new IllegalStateException("Legacy receipt has no verified hierarchy");
            }
            if (!expectedTable.equals(table)||!expectedParent.equals(parent))
                throw new IllegalStateException("Acknowledged record mapping mismatch");
        }
    }

    private static Receipt receipt(SQLiteDatabase db,String[] key) {
        try(Cursor c=db.query("digital_receipts",new String[]{"revision","hash","table_name","parent_id"},
                RECORD,key,null,null,null)) {return c.moveToFirst()?new Receipt(c):null;}
    }

    public static final class Summary {
        public final int pending,blocked;public final long lastSent;
        Summary(int pending,int blocked,long lastSent){this.pending=pending;this.blocked=blocked;this.lastSent=lastSent;}
    }
    /** Counts and last acknowledgement are scoped to the exact project/account/link. */
    public Summary summary(String project,String owner,String link){
        synchronized(LOCK){
            String[] args={project,owner,link};int pending=0,blocked=0;long sent=0;
            SQLiteDatabase db=getReadableDatabase();
            try(Cursor c=db.rawQuery("SELECT COUNT(*), COALESCE(SUM(blocked),0) FROM digital_outbox WHERE project=? AND owner=? AND link=?",args)){if(c.moveToFirst()){pending=c.getInt(0);blocked=c.getInt(1);}}
            try(Cursor c=db.rawQuery("SELECT COALESCE(MAX(sent_at),0) FROM digital_receipts WHERE project=? AND owner=? AND link=?",args)){if(c.moveToFirst())sent=c.getLong(0);}
            return new Summary(pending,blocked,sent);
        }
    }
    /** Capture a projected snapshot only when different from the last acknowledged state.
     * Never adopt an unknown remote revision or overwrite a conflicting record.
     */
    long capture(String project,String owner,String link,String student,String recordId,String parentId,String table,Map<String,?> row){
        requireIdentity(project,owner,link,student,recordId,parentId,table,0);
        Map<String,Object> projected=DigitalStudyExportPolicy.project(table,row);
        if(projected.isEmpty())throw new IllegalArgumentException("No digital fields");
        String hash=DigitalStudyTextChunks.digest(new JSONObject(new TreeMap<>(projected)).toString());
        synchronized(LOCK){
            SQLiteDatabase db=getReadableDatabase();String[] key={project,owner,student,recordId};
            Receipt acknowledged=receipt(db,key);
            if(acknowledged!=null)acknowledged.requireMapping(table,parentId);
            long revision=acknowledged==null?0:acknowledged.revision;
            String oldHash=acknowledged==null?"":acknowledged.hash;
            boolean pending;
            try(Cursor c=db.query(TABLE,new String[]{"seq","link"},RECORD,key,null,null,"seq DESC","1")){pending=c.moveToFirst();if(pending&&!link.equals(c.getString(1)))return -2;}
            if(!pending&&hash.equals(oldHash))return -1;
            return enqueue(project,owner,link,student,recordId,parentId,table,projected,false,revision);
        }
    }
    /** Queue a tombstone only for a locally known canonical record. Immutable queued
     * predecessors must be acknowledged first; an unknown revision is never adopted. */
    long captureDeletion(String project,String owner,String link,String student,String recordId,String table) {
        return captureDeletion(project,owner,link,student,recordId,"",table);
    }
    long captureDeletion(String project,String owner,String link,String student,String recordId,String parentId,String table) {
        requireIdentity(project,owner,link,student,recordId,parentId,table,0);
        synchronized(LOCK){
            SQLiteDatabase db=getReadableDatabase();
            String[] key={project,owner,student,recordId};
            Receipt acknowledged=receipt(db,key);
            if(acknowledged!=null)acknowledged.requireMapping(table,parentId);
            long revision=acknowledged==null?0:acknowledged.revision;
            String hash=acknowledged==null?"":acknowledged.hash;
            Entry predecessor=null;
            try(Cursor c=db.query(TABLE,null,RECORD,key,null,null,"seq DESC","1")){
                if(c.moveToFirst())predecessor=new Entry(c);
            }
            if(predecessor!=null){
                if(!link.equals(predecessor.link))return -2;
                if(!table.equals(predecessor.table)||!parentId.equals(predecessor.parentId))
                    throw new IllegalStateException("Deletion mapping mismatch");
                if(predecessor.deleted)return predecessor.seq;
                // Its acknowledged revision will be inherited, even if this is an unsent creation.
                return enqueue(project,owner,link,student,recordId,parentId,table,java.util.Collections.emptyMap(),true,revision);
            }
            if(revision<1||DigitalStudyTextChunks.digest("").equals(hash))return -1;
            return enqueue(project,owner,link,student,recordId,parentId,table,java.util.Collections.emptyMap(),true,revision);
        }
    }
    /** Withdrawal is a tombstone for previously acknowledged content only.
     * Never invent a revision, change an existing FIFO operation, or adopt a
     * receipt from a different grant. A pending chain requires reconciliation. */
    static final String WITHDRAWAL_RECEIPT = RECORD+" AND link=? AND table_name='school_book_chapter_contents' AND parent_id=? AND revision>0 AND hash<>?";
    long captureApprovalWithdrawal(String project,String owner,String link,String student,String recordId,String parentId){
        String table=DigitalStudyContentCapture.CONTENT;
        requireIdentity(project,owner,link,student,recordId,parentId,table,0);
        synchronized(LOCK){
            SQLiteDatabase db=getReadableDatabase();
            String[] record={project,owner,student,recordId};
            try(Cursor pending=db.query(TABLE,new String[]{"seq"},RECORD,record,null,null,null,"1")){
                if(pending.moveToFirst())return -2;
            }
            try(Cursor acknowledged=db.query("digital_receipts",new String[]{"revision"},WITHDRAWAL_RECEIPT,
                    new String[]{project,owner,student,recordId,link,parentId,DigitalStudyTextChunks.digest("")},null,null,null,"1")){
                if(!acknowledged.moveToFirst())return -1;
                return enqueue(project,owner,link,student,recordId,parentId,table,java.util.Collections.emptyMap(),true,acknowledged.getLong(0));
            }
        }
    }

    public static final class Entry {
        public final long seq, expectedRevision;
        public final String project, owner, link, student, recordId, parentId, table;
        public final boolean deleted;
        public final int failures;
        private final String payload;
        Entry(Cursor c) {
            seq=c.getLong(c.getColumnIndexOrThrow("seq"));
            project=str(c,"project"); owner=str(c,"owner"); link=str(c,"link"); student=str(c,"student");
            recordId=str(c,"record_id"); parentId=str(c,"parent_id"); table=str(c,"table_name");
            payload=str(c,"payload"); deleted=c.getInt(c.getColumnIndexOrThrow("deleted"))!=0;
            expectedRevision=c.getLong(c.getColumnIndexOrThrow("expected"));
            failures=c.getInt(c.getColumnIndexOrThrow("failures"));
        }
        private static String str(Cursor c,String key) {return c.getString(c.getColumnIndexOrThrow(key));}
        Map<String,Object> row() throws org.json.JSONException {
            Map<String,Object> row=new HashMap<>();
            if (!deleted) {
                JSONObject json=new JSONObject(payload);
                Iterator<String> keys=json.keys();
                while(keys.hasNext()){String key=keys.next();row.put(key,json.get(key));}
            }
            return row;
        }
        String[] recordArgs(){return new String[]{project,owner,student,recordId};}
    }
    private static void requireIdentity(String project,String owner,String link,String student,String recordId,
                                        String parentId,String table,long expectedRevision) {
        if(project==null||project.isEmpty()||owner==null||owner.isEmpty()||owner.contains("/")
                ||!DigitalStudyPairingRepository.validId(link)||!DigitalStudyPairingRepository.validId(student)
                ||!DigitalStudyPairingRepository.validId(recordId)||parentId==null||recordId.equals(parentId)
                ||(!parentId.isEmpty()&&!DigitalStudyPairingRepository.validId(parentId))
                ||DigitalStudyExportPolicy.scopeFor(table).isEmpty()||expectedRevision<0
                ||DigitalStudyHierarchy.parentTable(table).isEmpty()!=parentId.isEmpty())
            throw new IllegalArgumentException("Invalid queued identity");
    }
    /** Queue an immutable snapshot only; an edit during upload becomes a separate FIFO entry.
     * expectedRevision is the last verified remote revision for the first queued operation.
     * A subsequent operation inherits its predecessor's acknowledged server revision.
     */
    public long enqueue(String project,String owner,String link,String student,String recordId,
                        String parentId,String table,Map<String,?> row,boolean deleted,long expectedRevision) {
        requireIdentity(project,owner,link,student,recordId,parentId,table,expectedRevision);
        String payload="";
        if(!deleted){
            Map<String,Object> projected=DigitalStudyExportPolicy.project(table,row);
            if(projected.isEmpty())throw new IllegalArgumentException("No digital fields");
            payload=new JSONObject(new TreeMap<>(projected)).toString();
            DigitalStudyTextChunks.encode(payload);
        }
        String[] key={project,owner,student,recordId};
        synchronized(LOCK){
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
            try{
                Receipt acknowledged=receipt(db,key);
                if(acknowledged!=null)acknowledged.requireMapping(table,parentId);
                boolean predecessor=false;
                try(Cursor c=db.query(TABLE,null,RECORD,key,null,null,"seq DESC","1")){
                    if(c.moveToFirst()){
                        predecessor=true;Entry e=new Entry(c);
                        if(!link.equals(e.link)||!table.equals(e.table)||!parentId.equals(e.parentId))
                            throw new IllegalStateException("Pending record belongs to another grant or mapping");
                        if(e.deleted==deleted && e.payload.equals(payload)){db.setTransactionSuccessful();return e.seq;}
                    }
                }
                if(!predecessor&&acknowledged!=null&&expectedRevision!=acknowledged.revision)
                    throw new IllegalStateException("Queued revision differs from acknowledged revision");
                if(deleted&&!predecessor&&expectedRevision==0)
                    throw new IllegalArgumentException("No published or pending record");
                ContentValues v=new ContentValues();
                v.put("project",project);v.put("owner",owner);v.put("link",link);v.put("student",student);
                v.put("record_id",recordId);v.put("parent_id",parentId);v.put("table_name",table);
                v.put("payload",payload);v.put("deleted",deleted?1:0);v.put("expected",expectedRevision);
                long seq=db.insertOrThrow(TABLE,null,v);db.setTransactionSuccessful();return seq;
            }finally{db.endTransaction();}
        }
    }
    // Identity comparisons deliberately span grants for the same canonical owner/student,
    // so a stale pending operation on another grant cannot be bypassed.
    private static final String SAME_STUDENT =
            "p.project=q.project AND p.owner=q.owner AND p.student=q.student";
    private static final String HEAD =
            "q.project=? AND q.owner=? AND q.link=? AND q.blocked=0" +
            " AND NOT EXISTS (SELECT 1 FROM digital_outbox p WHERE "+SAME_STUDENT+
            " AND p.record_id=q.record_id AND p.seq<q.seq)";
    private static final String PARENT_TYPE = DigitalStudyHierarchy.parentTableSql();
    private static final String TOMBSTONE_HASH = DigitalStudyTextChunks.digest("");
    private static final String ELIGIBLE =
            " AND ((q.parent_id='' AND ("+PARENT_TYPE+")='') OR (q.parent_id<>'' AND ("+PARENT_TYPE+")<>''))"+
            " AND ((q.deleted=0 AND (q.parent_id='' OR ("+
            " EXISTS (SELECT 1 FROM digital_receipts p WHERE "+SAME_STUDENT+
            " AND p.record_id=q.parent_id AND p.table_name=("+PARENT_TYPE+") AND p.revision>0 AND p.hash<>?)"+
            " AND NOT EXISTS (SELECT 1 FROM digital_outbox p WHERE "+SAME_STUDENT+
            " AND p.record_id=q.parent_id AND (p.seq<q.seq OR p.blocked<>0))"+
            " ))) OR (q.deleted=1"+
            // Child deletion is allowed even if its parent is missing; a parent
            // deletion waits for all known live children and earlier child work.
            " AND NOT EXISTS (SELECT 1 FROM digital_receipts p WHERE "+SAME_STUDENT+
            " AND p.parent_id=q.record_id AND p.hash<>?)"+
            " AND NOT EXISTS (SELECT 1 FROM digital_outbox p WHERE "+SAME_STUDENT+
            " AND p.parent_id=q.record_id AND p.seq<q.seq)))";

    /** Oldest eligible record head: children wait for the acknowledged parent,
     * and parent tombstones wait for known live children to be tombstoned. */
    public Entry next(String project,String owner,String link,long now) {
        synchronized(LOCK){
            try(Cursor c=getReadableDatabase().rawQuery(
                    "SELECT q.* FROM digital_outbox q WHERE "+HEAD+ELIGIBLE+" AND q.retry_at<=? ORDER BY q.seq LIMIT 1",
                    new String[]{project,owner,link,TOMBSTONE_HASH,TOMBSTONE_HASH,Long.toString(now)})){
                return c.moveToFirst()?new Entry(c):null;
            }
        }
    }
    /** Same eligibility as next, excluding only the time gate. A waiting child
     * with no runnable dependency is not treated as a retryable head. */
    boolean hasRetryableHead(String project,String owner,String link) {
        synchronized(LOCK){
            try(Cursor c=getReadableDatabase().rawQuery(
                    "SELECT 1 FROM digital_outbox q WHERE "+HEAD+ELIGIBLE+" LIMIT 1",
                    new String[]{project,owner,link,TOMBSTONE_HASH,TOMBSTONE_HASH})){return c.moveToFirst();}
        }
    }
    // The existing Start test sync dialog approves ONLY profile/progress. Even
    // a wider server grant and locally queued extended records cannot enlarge it.
    private static final String PILOT_SCOPE = " AND q.student=? AND ((q.table_name='student_profiles' AND CAST(? AS INTEGER)=1)"
            + " OR (q.table_name='lesson_progress' AND CAST(? AS INTEGER)=1))";

    Entry nextPilot(String project,String owner,String link,String student,
                    boolean profile,boolean progress,long now) {
        if(!DigitalStudyPairingRepository.validId(student))throw new IllegalArgumentException("Student required");
        synchronized(LOCK){
            try(Cursor c=getReadableDatabase().rawQuery(
                    "SELECT q.* FROM digital_outbox q WHERE "+HEAD+ELIGIBLE+PILOT_SCOPE+
                            " AND q.retry_at<=? ORDER BY q.seq LIMIT 1",
                    new String[]{project,owner,link,TOMBSTONE_HASH,TOMBSTONE_HASH,student,
                            profile?"1":"0",progress?"1":"0",Long.toString(now)})){
                return c.moveToFirst()?new Entry(c):null;
            }
        }
    }

    boolean hasPilotRetryableHead(String project,String owner,String link,String student,
                                  boolean profile,boolean progress) {
        if(!DigitalStudyPairingRepository.validId(student))throw new IllegalArgumentException("Student required");
        synchronized(LOCK){
            try(Cursor c=getReadableDatabase().rawQuery(
                    "SELECT 1 FROM digital_outbox q WHERE "+HEAD+ELIGIBLE+PILOT_SCOPE+" LIMIT 1",
                    new String[]{project,owner,link,TOMBSTONE_HASH,TOMBSTONE_HASH,student,
                            profile?"1":"0",progress?"1":"0"})){return c.moveToFirst();}
        }
    }

    // Separate extended selector: exact student and explicitly consented tables.
    // Smart Exam has a separate selector even though the server scope is shared.
    static final String EXTENDED_SCOPE =
            " AND q.student=? AND ((q.table_name IN ('school_curriculum_profiles','school_subjects','school_books') AND CAST(? AS INTEGER)=1)"
            + " OR (q.table_name IN ('school_book_chapters','school_book_chapter_contents','school_book_chapter_pages') AND CAST(? AS INTEGER)=1 AND CAST(? AS INTEGER)=1)"
            + " OR (q.table_name='quiz_attempts' AND CAST(? AS INTEGER)=1) OR (q.table_name='smart_exam_results' AND CAST(? AS INTEGER)=1))";
    private static String[] extendedArgs(String project,String owner,String link,String student,java.util.List<?> consent,java.util.List<?> server){
        if(!DigitalStudyPairingRepository.validId(student))throw new IllegalArgumentException("Student required");
        java.util.List<String> allowed=DigitalStudyPublicationPolicy.allowedScopes(server,consent);
        String curriculum=allowed.contains("curriculum")?"1":"0",digital=allowed.contains("digital_content")?"1":"0",quiz=allowed.contains("quiz_results")?"1":"0";
        return new String[]{project,owner,link,TOMBSTONE_HASH,TOMBSTONE_HASH,student,curriculum,curriculum,digital,quiz,allowed.contains(DigitalStudyPublicationPolicy.SMART_EXAM)?"1":"0"};
    }
    Entry nextExtended(String project,String owner,String link,String student,java.util.List<?> consent,java.util.List<?> server,long now){
        synchronized(LOCK){
            String[] base=extendedArgs(project,owner,link,student,consent,server);
            String[] args=java.util.Arrays.copyOf(base,base.length+1);args[base.length]=Long.toString(now);
            try(Cursor c=getReadableDatabase().rawQuery(
                    "SELECT q.* FROM digital_outbox q WHERE "+HEAD+ELIGIBLE+EXTENDED_SCOPE+" AND q.retry_at<=? ORDER BY q.seq LIMIT 1",args)){
                return c.moveToFirst()?new Entry(c):null;
            }
        }
    }
    boolean hasExtendedRetryableHead(String project,String owner,String link,String student,java.util.List<?> consent,java.util.List<?> server){
        synchronized(LOCK){
            try(Cursor c=getReadableDatabase().rawQuery("SELECT 1 FROM digital_outbox q WHERE "+HEAD+ELIGIBLE+EXTENDED_SCOPE+" LIMIT 1",
                    extendedArgs(project,owner,link,student,consent,server))){return c.moveToFirst();}
        }
    }

    /** Remove exactly the acknowledged operation; update only its immediate successor. */
    void acknowledge(Entry e,long revision) {
        if(revision<1)throw new IllegalArgumentException("Invalid committed revision");
        synchronized(LOCK){
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
            try{
                if(db.delete(TABLE,"seq=? AND "+RECORD,new String[]{Long.toString(e.seq),e.project,e.owner,e.student,e.recordId})==1){
                    ContentValues receipt=new ContentValues();receipt.put("project",e.project);receipt.put("owner",e.owner);receipt.put("student",e.student);receipt.put("record_id",e.recordId);receipt.put("link",e.link);receipt.put("revision",revision);receipt.put("hash",DigitalStudyTextChunks.digest(e.payload));receipt.put("sent_at",System.currentTimeMillis());receipt.put("table_name",e.table);receipt.put("parent_id",e.parentId);
                    if(db.insertWithOnConflict("digital_receipts",null,receipt,SQLiteDatabase.CONFLICT_REPLACE)==-1)throw new IllegalStateException("Receipt not stored");
                    try(Cursor c=db.query(TABLE,new String[]{"seq"},RECORD,e.recordArgs(),null,null,"seq ASC","1")){
                        if(c.moveToFirst()){
                            ContentValues v=new ContentValues();v.put("expected",revision);
                            db.update(TABLE,v,"seq=?",new String[]{Long.toString(c.getLong(0))});
                        }
                    }
                }
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }
    }
    // Negative retry_at is reserved for a source preflight block before any
    // recorded send failure. Network/conflict/exhausted retries stay blocked.
    static final String SOURCE_BLOCKED_HEAD = "project=? AND owner=? AND link=? AND student=? AND record_id=?"
            +" AND parent_id=? AND table_name='school_book_chapter_contents' AND deleted=0 AND payload=?"
            +" AND blocked=1 AND failures=0 AND retry_at=-1"
            +" AND NOT EXISTS (SELECT 1 FROM digital_outbox p WHERE p.project=digital_outbox.project"
            +" AND p.owner=digital_outbox.owner AND p.student=digital_outbox.student"
            +" AND p.record_id=digital_outbox.record_id AND p.seq<digital_outbox.seq)";
    void blockUnapprovedSummary(Entry e){
        if(e.deleted||!"school_book_chapter_contents".equals(e.table)||e.failures!=0){
            failed(e,false,System.currentTimeMillis());return;
        }
        synchronized(LOCK){
            ContentValues v=new ContentValues();v.put("blocked",1);v.put("retry_at",-1);
            getWritableDatabase().update(TABLE,v,"seq=? AND failures=0 AND blocked=0",
                    new String[]{Long.toString(e.seq)});
        }
    }
    /** Only called from the receipt-fenced, currently approved source scan.
     * Restore eligibility for the same immutable FIFO head, not a newer edit.
     * Never clear a network/revision conflict or adopt a server revision. */
    int recoverApprovedSummary(String project,String owner,String link,String student,String recordId,String parentId,Map<String,?> row){
        String table="school_book_chapter_contents";
        requireIdentity(project,owner,link,student,recordId,parentId,table,0);
        Map<String,Object> projected=DigitalStudyExportPolicy.project(table,row);
        if(projected.isEmpty()||!projected.equals(row))return 0;
        String payload=new JSONObject(new TreeMap<>(projected)).toString();
        synchronized(LOCK){
            ContentValues v=new ContentValues();v.put("blocked",0);v.put("retry_at",0);
            return getWritableDatabase().update(TABLE,v,SOURCE_BLOCKED_HEAD,
                    new String[]{project,owner,link,student,recordId,parentId,payload});
        }
    }
    void failed(Entry e,boolean retryable,long now) {
        synchronized(LOCK){
            ContentValues v=new ContentValues();int n=Math.min(e.failures+1,DigitalStudyRetry.MAX_FAILURES);
            v.put("failures",n);v.put("blocked",!retryable||n>=DigitalStudyRetry.MAX_FAILURES?1:0);
            v.put("retry_at",now+DigitalStudyRetry.delayMillis(n));
            getWritableDatabase().update(TABLE,v,"seq=? AND failures=?",new String[]{Long.toString(e.seq),Integer.toString(e.failures)});
        }
    }
    /** Remove local pending copies when the corresponding pairing is revoked.
     * Never deletes original study records. Invoke only after confirmed revocation or explicit discard.
     */
    public int discardGrant(String project,String owner,String link) {
        synchronized(LOCK){return getWritableDatabase().delete(TABLE,"project=? AND owner=? AND link=?",new String[]{project,owner,link});}
    }
}

