package com.tridev.studysaathi;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.tridev.studysaathi.data.content.storage.DigitalChapterFiles;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterPageEntity;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class DigitalChapterExportTest {
    @Test
    public void chapterKeepsEveryPageInOrderAndEscapesScannedMarkup() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ArrayList<SchoolBookChapterPageEntity> pages = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            SchoolBookChapterPageEntity page = new SchoolBookChapterPageEntity();
            page.setChapterPageRowId(i);
            page.setSourceDocumentPageNumber(i);
            page.setPageTitle("Section " + i);
            page.setRawOcrText("पहली पंक्ति " + i + "\n<script>text</script>\nआखिरी पंक्ति " + i);
            pages.add(page);
        }

        File exported = DigitalChapterFiles.export(context, "Fractions & diagrams", pages);
        try {
            String html = new String(Files.readAllBytes(exported.toPath()), StandardCharsets.UTF_8);
            assertTrue(html.contains("Fractions &amp; diagrams"));
            assertTrue(html.contains("&lt;script&gt;text&lt;/script&gt;"));
            assertFalse(html.contains("<script>"));
            int previous = -1;
            for (int i = 1; i <= 20; i++) {
                int anchor = html.indexOf("<article id=\"page-" + i + "\">");
                assertTrue(anchor > previous);
                assertTrue(html.contains("आखिरी पंक्ति " + i + "</p>"));
                previous = anchor;
            }
            assertEquals(20, html.split("<article id=", -1).length - 1);
        } finally {
            Files.deleteIfExists(exported.toPath());
        }
    }
}
