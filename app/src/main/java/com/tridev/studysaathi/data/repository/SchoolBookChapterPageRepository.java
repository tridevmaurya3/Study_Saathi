package com.tridev.studysaathi.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.tridev.studysaathi.data.local.dao
        .SchoolBookChapterPageDao;
import com.tridev.studysaathi.data.local.database
        .StudySaathiDatabase;
import com.tridev.studysaathi.data.local.entity
        .SchoolBookChapterPageEntity;

import java.util.ArrayList;
import java.util.List;

public final class SchoolBookChapterPageRepository {

    @NonNull
    private final SchoolBookChapterPageDao pageDao;
    private final Context appContext;
    private final StudySaathiDatabase database;

    @NonNull
    private final Handler mainThreadHandler;

    public SchoolBookChapterPageRepository(
            @NonNull Context context
    ) {
        appContext = context.getApplicationContext();
        database =
                StudySaathiDatabase.getInstance(
                        context.getApplicationContext()
                );

        pageDao =
                database.schoolBookChapterPageDao();

        mainThreadHandler =
                new Handler(Looper.getMainLooper());
    }

    public void getPagesForChapter(
            long chapterRowId,
            @NonNull PagesCallback callback
    ) {
        execute(() -> {
            validateChapterRowId(chapterRowId);

            List<SchoolBookChapterPageEntity> pages =
                    pageDao.getPagesForChapter(
                            chapterRowId
                    );

            for (SchoolBookChapterPageEntity page : pages)
                com.tridev.studysaathi.data.content.structured.SavedOcrUpgrade.upgradeStored(appContext,pageDao,page);
            postPages(callback, pages);
        }, callback::onError);
    }

    public void getApprovedPagesForChapter(
            long chapterRowId,
            @NonNull PagesCallback callback
    ) {
        execute(() -> {
            validateChapterRowId(chapterRowId);

            List<SchoolBookChapterPageEntity> pages =
                    pageDao.getApprovedPagesForChapter(
                            chapterRowId
                    );

            for (SchoolBookChapterPageEntity page : pages)
                com.tridev.studysaathi.data.content.structured.SavedOcrUpgrade.upgradeStored(appContext,pageDao,page);
            postPages(callback, pages);
        }, callback::onError);
    }

    public void getApprovedPageByOrder(
            long chapterRowId,
            int pageOrder,
            @NonNull SinglePageCallback callback
    ) {
        execute(() -> {
            validateChapterRowId(chapterRowId);

            if (pageOrder <= 0) {
                throw new IllegalArgumentException(
                        "A valid chapter page order is required."
                );
            }

            SchoolBookChapterPageEntity page =
                    pageDao.getApprovedPageByOrder(
                            chapterRowId,
                            pageOrder
                    );

            com.tridev.studysaathi.data.content.structured.SavedOcrUpgrade.upgradeStored(appContext,pageDao,page);
            mainThreadHandler.post(
                    () -> callback.onSuccess(page)
            );
        }, callback::onError);
    }

    /**
     * पहली बार निकले page drafts save करता है। Existing page order होने पर
     * ABORT होगा; accidental overwrite नहीं होगा।
     */
    public void saveNewPagesForParentReview(
            long chapterRowId,
            @NonNull List<SchoolBookChapterPageEntity> pages,
            @NonNull SavePagesCallback callback
    ) {
        saveNewPagesForParentReview(chapterRowId, pages, -1L, true, callback);
    }

    /** Append or insert next to a stable existing page ID without deleting old content. */
    public void saveNewPagesForParentReview(long chapterRowId,
            @NonNull List<SchoolBookChapterPageEntity> pages, long anchorPageId,
            boolean afterAnchor, @NonNull SavePagesCallback callback) {
        execute(() -> {
            validateChapterRowId(chapterRowId);
            int saved = database.runInTransaction(() -> {
                List<SchoolBookChapterPageEntity> old = pageDao.getPagesForChapter(chapterRowId);
                int order = pageDao.getMaximumPageOrder(chapterRowId) + 1;
                if (anchorPageId >= 0) {
                    if (anchorPageId == 0) {
                        order = 1;
                    } else {
                        SchoolBookChapterPageEntity anchor = pageDao.getPageByRowId(anchorPageId);
                        if (anchor == null || anchor.getChapterRowId() != chapterRowId) {
                            throw new IllegalStateException("Selected page is no longer available.");
                        }
                        order = anchor.getPageOrder() + (afterAnchor ? 1 : 0);
                    }
                }
                ArrayList<SchoolBookChapterPageEntity> newPages = preparePages(chapterRowId, pages);
                // A retry of the exact same source file must not create duplicate pages.
                java.util.HashSet<String> storedImages = new java.util.HashSet<>();
                java.util.HashSet<String> existingHashes = new java.util.HashSet<>();
                for (SchoolBookChapterPageEntity page : old) {
                    if (!page.getPersistentPageImagePath().isEmpty()) {
                        storedImages.add(page.getPersistentPageImagePath());
                        String hash = scanHash(page.getPersistentPageImagePath());
                        if (hash != null) existingHashes.add(hash);
                    }
                }
                newPages.removeIf(page -> !page.getPersistentPageImagePath().isEmpty()
                        && (!storedImages.add(page.getPersistentPageImagePath())
                        || isDuplicateHash(existingHashes, scanHash(page.getPersistentPageImagePath()))));
                if (newPages.isEmpty()) return 0;
                final int insertion = order;
                // Descending updates avoid collisions on the unique chapter/page_order index.
                for (int i = old.size() - 1; i >= 0; i--) {
                    SchoolBookChapterPageEntity page = old.get(i);
                    if (page.getPageOrder() >= insertion) {
                        page.setPageOrder(page.getPageOrder() + newPages.size());
                        ensureUpdated(pageDao.updatePage(page));
                    }
                }
                for (int i = 0; i < newPages.size(); i++) {
                    newPages.get(i).setPageOrder(insertion + i);
                }
                return pageDao.insertPages(newPages).size();
            });
            mainThreadHandler.post(() -> callback.onSuccess(saved));
        }, callback::onError);
    }

    /**
     * केवल Parent-confirmed replacement action से call करें।
     */
    public void replacePagesAfterParentConfirmation(
            long chapterRowId,
            @NonNull List<SchoolBookChapterPageEntity> pages,
            @NonNull SavePagesCallback callback
    ) {
        execute(() -> {
            validateChapterRowId(chapterRowId);

            ArrayList<SchoolBookChapterPageEntity>
                    preparedPages =
                    preparePages(
                            chapterRowId,
                            pages
                    );

            List<Long> insertedIds =
                    pageDao.replacePagesForChapter(
                            chapterRowId,
                            preparedPages
                    );

            mainThreadHandler.post(
                    () -> callback.onSuccess(
                            insertedIds.size()
                    )
            );
        }, callback::onError);
    }

    /** Parent-confirmed single-row delete; preserve stable IDs and close order gaps atomically. */
    public void deleteSavedPage(long chapterId, long pageId, @NonNull OperationCallback callback) {
        execute(() -> {
            validateChapterRowId(chapterId);
            database.runInTransaction(() -> {
                SchoolBookChapterPageEntity target = pageDao.getPageByRowId(pageId);
                if (target == null || target.getChapterRowId() != chapterId)
                    throw new IllegalStateException("Selected page is no longer available.");
                com.tridev.studysaathi.family.DigitalStudyContentDeletionJournal.recordExplicit(
                        database.getOpenHelper().getWritableDatabase(), "school_book_chapter_pages", pageId);
                ensureUpdated(pageDao.deletePage(target));
                List<SchoolBookChapterPageEntity> remaining = pageDao.getPagesForChapter(chapterId);
                int order = 1;
                // Ascending order shifts downward without colliding with the unique index.
                for (SchoolBookChapterPageEntity page : remaining) {
                    if (page.getPageOrder() != order) {
                        page.setPageOrder(order);
                        ensureUpdated(pageDao.updatePage(page));
                    }
                    order++;
                }
                if (pageDao.countApprovedPagesForChapter(chapterId) == 0)
                    database.schoolBookChapterDao().setParentConfirmed(chapterId, false, System.currentTimeMillis());
            });
            postOperationSuccess(callback);
        }, callback::onError);
    }

    /** Replace exactly one page after explicit parent confirmation, preserving its ID and order. */
    public void replaceSavedPage(long chapterId, long pageId,
            @NonNull List<SchoolBookChapterPageEntity> replacements, @NonNull SavePagesCallback callback) {
        execute(() -> {
            validateChapterRowId(chapterId);
            if (replacements.size() != 1) throw new IllegalArgumentException("Select exactly one replacement page.");
            database.runInTransaction(() -> {
                SchoolBookChapterPageEntity original = pageDao.getPageByRowId(pageId);
                if (original == null || original.getChapterRowId() != chapterId)
                    throw new IllegalStateException("Selected page is no longer available.");
                SchoolBookChapterPageEntity replacement = replacements.get(0);
                if (!replacement.hasReadableContent()) throw new IllegalArgumentException("Replacement page has no readable content.");
                replacement.prepareForInsert(chapterId, original.getPageOrder());
                replacement.setChapterPageRowId(pageId);
                replacement.setChapterPageId(original.getChapterPageId());
                replacement.setCreatedAt(original.getCreatedAt());
                replacement.setParentApproved(false);
                ensureUpdated(pageDao.updatePage(replacement));
                if (pageDao.countApprovedPagesForChapter(chapterId) == 0)
                    database.schoolBookChapterDao().setParentConfirmed(chapterId, false, System.currentTimeMillis());
            });
            mainThreadHandler.post(() -> callback.onSuccess(1));
        }, callback::onError);
    }

    private static boolean isDuplicateHash(java.util.Set<String> hashes, String hash) {
        return hash != null && !hashes.add(hash);
    }

    /** Compare-and-set prevents an older AI draft from replacing a concurrent edit or rescan. */
    public void applyReviewedOcr(long chapterId, long pageId, String imagePath, String before,
                                 String reviewed, @NonNull OperationCallback callback) {
        execute(() -> {
            validateChapterRowId(chapterId);
            if (reviewed.trim().isEmpty()) throw new IllegalArgumentException("Review text is required.");
            ensureUpdated(pageDao.upgradeOcrIfUnchanged(chapterId, pageId, imagePath, before,
                    reviewed, System.currentTimeMillis()));
            postOperationSuccess(callback);
        }, callback::onError);
    }

    public void updateDigitalText(long chapterId, long pageId, @NonNull String title, @NonNull String text,
                                  @NonNull OperationCallback callback) {
        execute(() -> {
            validateChapterRowId(chapterId);
            if (title.trim().isEmpty() || text.trim().isEmpty()) {
                throw new IllegalArgumentException("Page title and text are required.");
            }
            ensureUpdated(pageDao.updateDigitalText(chapterId, pageId, title, text,
                    System.currentTimeMillis()));
            postOperationSuccess(callback);
        }, callback::onError);
    }

    public void setPageParentApproved(
            long pageRowId,
            boolean approved,
            @NonNull OperationCallback callback
    ) {
        execute(() -> {
            if (pageRowId <= 0L) {
                throw new IllegalArgumentException(
                        "A valid chapter page is required."
                );
            }

            int updatedRows =
                    pageDao.updateParentApproval(
                            pageRowId,
                            approved,
                            System.currentTimeMillis()
                    );

            ensureUpdated(updatedRows);
            postOperationSuccess(callback);
        }, callback::onError);
    }

    public void publishChapter(long chapterRowId, @NonNull CountOperationCallback callback) {
        execute(() -> {
            validateChapterRowId(chapterRowId);
            int updatedRows = database.runInTransaction(() -> {
                long now = System.currentTimeMillis();
                int count = pageDao.updateAllPageApprovalsForChapter(chapterRowId, true, now);
                ensureUpdated(count);
                ensureUpdated(database.schoolBookChapterDao()
                        .setParentConfirmed(chapterRowId, true, now));
                return count;
            });
            mainThreadHandler.post(() -> callback.onSuccess(updatedRows));
        }, callback::onError);
    }

    public void countApprovedPages(
            long chapterRowId,
            @NonNull CountOperationCallback callback
    ) {
        execute(() -> {
            validateChapterRowId(chapterRowId);

            int count =
                    pageDao.countApprovedPagesForChapter(
                            chapterRowId
                    );

            mainThreadHandler.post(
                    () -> callback.onSuccess(count)
            );
        }, callback::onError);
    }

    @NonNull
    private static ArrayList<SchoolBookChapterPageEntity>
    preparePages(
            long chapterRowId,
            @NonNull List<SchoolBookChapterPageEntity> pages
    ) {
        if (pages.isEmpty()) {
            throw new IllegalArgumentException(
                    "At least one chapter page is required."
            );
        }

        ArrayList<SchoolBookChapterPageEntity>
                preparedPages =
                new ArrayList<>();

        int pageOrder = 1;

        for (SchoolBookChapterPageEntity page
                : pages) {

            if (page == null
                    || !page.hasReadableContent()) {
                throw new IllegalArgumentException(
                        "Every chapter page must contain "
                                + "readable content."
                );
            }

            page.prepareForInsert(
                    chapterRowId,
                    pageOrder
            );

            page.setParentApproved(false);
            preparedPages.add(page);
            pageOrder++;
        }

        return preparedPages;
    }

    @Nullable
    private static String scanHash(String path) {
        try (java.io.FileInputStream stream = new java.io.FileInputStream(path)) {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[32768];
            int count;
            while ((count = stream.read(buf)) != -1) digest.update(buf, 0, count);
            return android.util.Base64.encodeToString(digest.digest(), android.util.Base64.NO_WRAP);
        } catch (Exception ignored) { return null; }
    }

    private void execute(
            @NonNull Runnable operation,
            @NonNull ErrorCallback errorCallback
    ) {
        StudySaathiDatabase.databaseWriteExecutor
                .execute(() -> {
                    try {
                        operation.run();
                    } catch (Exception exception) {
                        mainThreadHandler.post(
                                () -> errorCallback.onError(
                                        exception
                                )
                        );
                    }
                });
    }

    private void postPages(
            @NonNull PagesCallback callback,
            @NonNull List<SchoolBookChapterPageEntity> pages
    ) {
        ArrayList<SchoolBookChapterPageEntity> copy =
                new ArrayList<>(pages);

        mainThreadHandler.post(
                () -> callback.onSuccess(copy)
        );
    }

    private void postOperationSuccess(
            @NonNull OperationCallback callback
    ) {
        mainThreadHandler.post(
                callback::onSuccess
        );
    }

    private static void validateChapterRowId(
            long chapterRowId
    ) {
        if (chapterRowId <= 0L) {
            throw new IllegalArgumentException(
                    "A valid exact chapter is required."
            );
        }
    }

    private static void ensureUpdated(
            int updatedRows
    ) {
        if (updatedRows <= 0) {
            throw new IllegalStateException(
                    "The chapter page was not updated."
            );
        }
    }

    public interface ErrorCallback {

        void onError(
                @NonNull Exception exception
        );
    }

    public interface PagesCallback
            extends ErrorCallback {

        void onSuccess(
                @NonNull List<SchoolBookChapterPageEntity> pages
        );
    }

    public interface SinglePageCallback
            extends ErrorCallback {

        void onSuccess(
                @Nullable SchoolBookChapterPageEntity page
        );
    }

    public interface SavePagesCallback
            extends ErrorCallback {

        void onSuccess(
                int savedPageCount
        );
    }

    public interface OperationCallback
            extends ErrorCallback {

        void onSuccess();
    }

    public interface CountOperationCallback
            extends ErrorCallback {

        void onSuccess(
                int count
        );
    }
}

