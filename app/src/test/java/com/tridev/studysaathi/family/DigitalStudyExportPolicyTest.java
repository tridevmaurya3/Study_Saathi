package com.tridev.studysaathi.family;

import org.junit.Test;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class DigitalStudyExportPolicyTest {
    @Test public void embeddedAssetReferencesAreRejected(){
        for(String value:java.util.List.of("scan /storage/private","scan content%3A%2F%2Fprivate","scan /data/user/0/file"))
            assertThrows(IllegalArgumentException.class,()->DigitalStudyExportPolicy.project("school_book_chapter_pages",Map.of("raw_ocr_text",value)));
    }
    @Test public void ocrSurvivesWhileScanAndLocalIdDoNot() {
        Map<String, Object> row = new HashMap<>();
        row.put("raw_ocr_text", "खाद्य पदार्थ — Sources of Food");
        row.put("persistent_page_image_path", "/storage/emulated/0/page.jpg");
        row.put("chapter_page_row_id", 100L);
        row.put("unknown_binary", new byte[]{1, 2, 3});
        Map<String, Object> result = DigitalStudyExportPolicy.project("school_book_chapter_pages", row);
        assertEquals(1, result.size());
        assertEquals(row.get("raw_ocr_text"), result.get("raw_ocr_text"));
    }

    @Test public void deniedPrivateTableAndUnknownTable() {
        Map<String, Object> row = new HashMap<>();
        row.put("student_name", "Student");
        assertTrue(DigitalStudyExportPolicy.project("doubt_history", row).isEmpty());
        assertTrue(DigitalStudyExportPolicy.project("private_notes", row).isEmpty());
        assertTrue(DigitalStudyExportPolicy.project("unknown", row).isEmpty());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsEncodedAssetInDigitalField() {
        Map<String, Object> row = new HashMap<>();
        row.put("raw_ocr_text", "data:image/png;base64,AAAA");
        DigitalStudyExportPolicy.project("school_book_chapter_pages", row);
    }

    @Test public void binaryNeverProjectsEvenInAllowedField() {
        Map<String, Object> row = new HashMap<>();
        row.put("raw_ocr_text", new byte[]{1});
        assertTrue(DigitalStudyExportPolicy.project("school_book_chapter_pages", row).isEmpty());
    }
}
