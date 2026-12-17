package com.tridev.studysaathi.ui;

import android.content.Context;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.tridev.studysaathi.R;
import com.tridev.studysaathi.databinding.ItemSchoolBookChapterBinding;
import com.tridev.studysaathi.databinding.ActivitySchoolBookChaptersBinding;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterEntity;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ChapterScanExportUiTest {
    @Test public void compactRowsAndSubjectButtonsInflate() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context context = new ContextThemeWrapper(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                    R.style.Theme_StudySaathi);
            LayoutInflater inflater = LayoutInflater.from(context);
            ItemSchoolBookChapterBinding card = ItemSchoolBookChapterBinding.inflate(inflater);
            assertSame(card.chapterLabelTextView.getParent(), card.chapterOptionalStatusTextView.getParent());
            assertSame(card.chapterLabelTextView.getParent(), card.parentConfirmationTextView.getParent());
            assertSame(card.parentConfirmationTextView.getParent(), card.chapterMoreButton.getParent());
            assertSame(card.chapterProgressTextView.getParent(), card.chapterEnabledCheckBox.getParent());
            assertSame(card.viewChapterButton.getParent(), card.editChapterButton.getParent());
            assertSame(card.editChapterButton.getParent(), card.scanChapterButton.getParent());
            ActivitySchoolBookChaptersBinding screen = ActivitySchoolBookChaptersBinding.inflate(inflater);
            assertSame(screen.previewSubjectPdfButton.getParent(), screen.shareSubjectPdfButton.getParent());
        });
    }

    @Test public void numericChapterOrderingDoesNotPutTenBeforeTwo() {
        List<SchoolBookChapterEntity> chapters = new ArrayList<>();
        for (String number : Arrays.asList("10", "2", "0", "1", "Appendix")) {
            SchoolBookChapterEntity entry = new SchoolBookChapterEntity();
            entry.setChapterNumber(number);
            chapters.add(entry);
        }
        chapters.sort(ChapterScanExportUi::compareChapters);
        assertEquals("0", chapters.get(0).getChapterNumber());
        assertEquals("1", chapters.get(1).getChapterNumber());
        assertEquals("2", chapters.get(2).getChapterNumber());
        assertEquals("10", chapters.get(3).getChapterNumber());
    }
}
