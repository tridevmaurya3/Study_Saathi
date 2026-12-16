package com.tridev.studysaathi;

import com.tridev.studysaathi.data.local.entity.DoubtHistoryEntity;
import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class DoubtHistoryFiltersTest {
    private static DoubtHistoryEntity item(long profile, String subject, String chapter, String question) {
        DoubtHistoryEntity item = new DoubtHistoryEntity();
        item.setProfileId(profile);
        item.setSubjectName(subject);
        item.setChapterTitle(chapter);
        item.setQuestionText(question);
        item.setAnswerText("Answer " + question);
        return item;
    }

    @Test public void allSubjectChapterAndSearchRespectProfile() {
        List<DoubtHistoryEntity> items = Arrays.asList(
                item(1, "Sanskrit", "Worship", "first"),
                item(1, "Sanskrit", "Grammar", "second"),
                item(1, "English", "Worship", "third"),
                item(2, "Sanskrit", "Worship", "first"));
        assertEquals(3, DoubtHistoryFilters.filter(items, 1, "", "", "").size());
        assertEquals(2, DoubtHistoryFilters.filter(items, 1, "Sanskrit", "", "").size());
        assertEquals(1, DoubtHistoryFilters.filter(items, 1, " Sanskrit ", "worship", "").size());
        assertEquals(1, DoubtHistoryFilters.filter(items, 1, "", "Worship", "third").size());
        assertEquals(1, DoubtHistoryFilters.filter(items, 1, "Sanskrit", "", "ANSWER SECOND").size());
        assertEquals(0, DoubtHistoryFilters.filter(items, 1, "English", "Grammar", "").size());
        assertEquals(1, DoubtHistoryFilters.filter(items, 2, "", "", "").size());
    }

    @Test public void chapterOptionsAreSubjectScopedDeduplicatedAndResettable() {
        List<DoubtHistoryEntity> items = Arrays.asList(
                item(1, "Sanskrit", "Worship", "first"),
                item(1, "Sanskrit", " worship ", "second"),
                item(1, "Sanskrit", "Grammar", "third"),
                item(1, "English", "Poetry", "fourth"));
        assertEquals(Arrays.asList("English", "Sanskrit"), DoubtHistoryFilters.subjects(items));
        assertEquals(Arrays.asList("Grammar", "Worship"), DoubtHistoryFilters.chapters(items, "Sanskrit"));
        assertEquals(Arrays.asList("Poetry"), DoubtHistoryFilters.chapters(items, "English"));
        assertEquals("", DoubtHistoryFilters.availableSelection(
                DoubtHistoryFilters.chapters(items, "English"), "Worship"));
    }
}
