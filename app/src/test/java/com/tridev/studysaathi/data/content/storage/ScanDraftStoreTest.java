package com.tridev.studysaathi.data.content.storage;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class ScanDraftStoreTest {
    @Rule public TemporaryFolder storage = new TemporaryFolder();

    @Test public void reopensFiftyPagesAndResumesInOrderAfterAnAbandonedBatch() throws IOException {
        File root = storage.getRoot();
        ScanDraftStore initial = new ScanDraftStore(root, 1, 0);
        for (int first = 1; first <= 50; first += 10) initial.append(batch(first, 10));
        File abandoned = new File(root, "scan_drafts/1_0/.incoming-interrupted");
        assertTrue(abandoned.mkdir());
        Files.write(new File(abandoned, "000001.jpg").toPath(), new byte[]{99});

        ScanDraftStore reopened = new ScanDraftStore(root, 1, 0);
        assertPages(reopened.pages(), 50);
        assertPages(reopened.append(batch(51, 3)), 53);
        assertFalse(abandoned.exists());
    }

    @Test public void failedBatchCannotReplaceCompletedPagesOrMixChapterWithBook() throws IOException {
        ScanDraftStore book = new ScanDraftStore(storage.getRoot(), 7, 0);
        ScanDraftStore chapter = new ScanDraftStore(storage.getRoot(), 7, 12);
        List<File> snapshot = book.append(batch(1, 10));
        assertTrue(chapter.pages().isEmpty());
        chapter.append(batch(1, 2));
        try {
            book.append(Arrays.asList(() -> new ByteArrayInputStream(new byte[]{11}), () -> {
                throw new IOException("Interrupted scanner result");
            }));
            fail("The incomplete batch must not publish");
        } catch (IOException expected) {
            assertEquals(snapshot, book.pages());
        }
        assertPages(chapter.pages(), 2);
        assertTrue(book.clearIfUnchanged(snapshot).isEmpty());
        assertPages(chapter.pages(), 2);
    }

    @Test public void completedImportDoesNotDiscardPagesAddedSinceItStarted() throws IOException {
        ScanDraftStore draft = new ScanDraftStore(storage.getRoot(), 2, 0);
        List<File> snapshot = draft.append(batch(1, 10));
        draft.append(batch(11, 1));
        assertPages(draft.clearIfUnchanged(snapshot), 11);
    }

    @Test public void deletesOnlyChosenPageAndAppendsAfterAnExistingLegacyBatch() throws IOException {
        ScanDraftStore draft = new ScanDraftStore(storage.getRoot(), 9, 0);
        List<File> first = draft.append(batch(1, 10));
        File legacyBatch = new File(first.get(0).getParentFile().getParentFile(), "batch-000011-legacy");
        assertTrue(legacyBatch.mkdir());
        File legacyPage = new File(legacyBatch, "000001.jpg");
        Files.write(legacyPage.toPath(), new byte[]{11});

        for (int i = 1; i < first.size(); i++) draft.removePage(first.get(i));
        assertEquals(Arrays.asList(first.get(0), legacyPage), draft.removePage(first.get(1)));
        List<File> appended = draft.append(batch(12, 1));
        assertEquals(3, appended.size());
        assertEquals(first.get(0), appended.get(0));
        assertEquals(legacyPage, appended.get(1));
        assertArrayEquals(new byte[]{12}, Files.readAllBytes(appended.get(2).toPath()));
        assertEquals(appended, new ScanDraftStore(storage.getRoot(), 9, 0).pages());
    }

    private static List<ScanDraftStore.PageSource> batch(int first, int count) {
        List<ScanDraftStore.PageSource> pages = new ArrayList<>();
        for (int i = first; i < first + count; i++) {
            byte pageNumber = (byte) i;
            pages.add(() -> new ByteArrayInputStream(new byte[]{pageNumber}));
        }
        return pages;
    }

    private static void assertPages(List<File> pages, int count) throws IOException {
        assertEquals(count, pages.size());
        for (int i = 0; i < count; i++) {
            assertArrayEquals(new byte[]{(byte) (i + 1)}, Files.readAllBytes(pages.get(i).toPath()));
        }
    }
}
