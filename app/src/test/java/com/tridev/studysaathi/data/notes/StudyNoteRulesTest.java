package com.tridev.studysaathi.data.notes;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class StudyNoteRulesTest {
 @Test public void profileIsolation(){assertFalse(StudyNoteRules.belongs(1,2));assertFalse(StudyNoteRules.belongs(0,0));assertTrue(StudyNoteRules.belongs(1,1));}
 @Test public void exactLegacyKey(){assertEquals("profile_12_subject_sanskrit_chapter_a_b",StudyNoteRules.legacyKey(12,"Sanskrit","A B"));}
 @Test public void duplicateCannotMigrate(){assertEquals(-1,StudyNoteRules.uniqueMatch(Arrays.asList("a","a"),"a"));assertEquals(0,StudyNoteRules.uniqueMatch(Arrays.asList("a","b"),"a"));}
 @Test public void legacyIdStable(){assertEquals(StudyNoteRules.legacyId("a"),StudyNoteRules.legacyId("a"));assertFalse(StudyNoteRules.legacyId("a").equals(StudyNoteRules.legacyId("b")));}
 @Test public void checklist(){String n="[ ] One\n[x] Two";assertEquals(50,StudyNoteRules.progress(n));assertEquals(100,StudyNoteRules.progress(StudyNoteRules.toggle(n,0,true)));assertEquals("[ ] One",StudyNoteRules.clearDone(n));}
}
