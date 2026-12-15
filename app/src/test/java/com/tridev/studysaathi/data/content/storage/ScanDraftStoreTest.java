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
