package com.tridev.studysaathi.family;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DigitalStudySourceBlockRecoveryTest {
    @Test public void recoverOnlyCurrentExactSourceBlockedHead(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File f=new File(c.getNoBackupFilesDir(),"source-block-"+java.util.UUID.randomUUID()+".db");
        try(DigitalStudyOutbox q=new DigitalStudyOutbox(c,f)){
            String p="demo",o="owner",l="11111111111111111111111111111111",
                    s="22222222222222222222222222222222",r="33333333333333333333333333333333",
                    parent="44444444444444444444444444444444",other="55555555555555555555555555555555";
            String t="school_book_chapter_contents";
            Map<String,Object> a=Map.of("chapter_introduction_english","A"),b=Map.of("chapter_introduction_english","B");
            long seq=q.enqueue(p,o,l,s,r,parent,t,a,false,0);
            // Seed the exact preflight entry from the private database; this test
            // isolates the recovery predicate from parent transport prerequisites.
            try(android.database.Cursor cur=q.getReadableDatabase().rawQuery("SELECT * FROM digital_outbox WHERE seq=?",new String[]{Long.toString(seq)})){
                assertTrue(cur.moveToFirst());q.blockUnapprovedSummary(new DigitalStudyOutbox.Entry(cur));
            }
            assertEquals(1,q.summary(p,o,l).blocked);
            assertEquals(0,q.recoverApprovedSummary(p,o,l,s,r,parent,b));
            assertEquals(0,q.recoverApprovedSummary(p,o,other,s,r,parent,a));
            assertEquals(0,q.recoverApprovedSummary(p,o,l,s,r,other,a));
            assertEquals(1,q.recoverApprovedSummary(p,o,l,s,r,parent,a));
            assertEquals(0,q.summary(p,o,l).blocked);
            try(android.database.Cursor cur=q.getReadableDatabase().rawQuery("SELECT * FROM digital_outbox WHERE seq=?",new String[]{Long.toString(seq)})){
                assertTrue(cur.moveToFirst());q.failed(new DigitalStudyOutbox.Entry(cur),false,100);
            }
            assertEquals(0,q.recoverApprovedSummary(p,o,l,s,r,parent,a));
            assertEquals(1,q.summary(p,o,l).blocked);
            assertEquals(1,q.summary(p,o,l).pending);
        }finally{SQLiteDatabase.deleteDatabase(f);}
    }
}
