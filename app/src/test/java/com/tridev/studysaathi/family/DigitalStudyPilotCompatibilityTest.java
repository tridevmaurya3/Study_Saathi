package com.tridev.studysaathi.family;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class DigitalStudyPilotCompatibilityTest {
    @Test public void preservesPilotPayloadsWithoutExtendingTheirScope() {
        verify("student_profiles", "profile", Map.of(
                "student_name", "विद्या", "education_board", "CBSE", "student_class", "6",
                "study_medium", "Hindi", "explanation_language", "English", "is_active", true));
        verify("lesson_progress", "progress", Map.of(
                "education_board", "CBSE", "student_class", "6", "subject_name", "गणित",
                "chapter_title", "Fractions", "progress_percent", 75.5, "is_completed", false,
                "last_studied_at", 1234L, "completed_at", 0L));
    }

    private static void verify(String table, String scope, Map<String,Object> expected) {
        Map<String,Object> input = new HashMap<>(expected);
        input.put("raw_ocr_text", "private");
        input.put("attempt_id", "other");
        input.put("owner_uid", "other");
        assertEquals(scope, DigitalStudyExportPolicy.scopeFor(table));
        assertEquals(expected, DigitalStudyExportPolicy.project(table, input));
    }
}
