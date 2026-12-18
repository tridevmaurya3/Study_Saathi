package com.tridev.studysaathi.data.local.dao;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;

import com.tridev.studysaathi.data.local.entity
        .SchoolBookChapterPageEntity;

import java.util.List;

@Dao
public interface SchoolBookChapterPageDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    long insertPage(
            @NonNull SchoolBookChapterPageEntity page
    );

    @Insert(onConflict = OnConflictStrategy.ABORT)
    List<Long> insertPages(
            @NonNull List<SchoolBookChapterPageEntity> pages
    );

    @Update
    int updatePage(
            @NonNull SchoolBookChapterPageEntity page
    );

    @Delete
    int deletePage(
            @NonNull SchoolBookChapterPageEntity page
    );

    @Nullable
    @Query(
            "SELECT * "
                    + "FROM school_book_chapter_pages "
                    + "WHERE chapter_page_row_id = :pageRowId "
                    + "LIMIT 1"
    )
    SchoolBookChapterPageEntity getPageByRowId(
            long pageRowId
    );

    @Nullable
    @Query(
            "SELECT * "
                    + "FROM school_book_chapter_pages "
                    + "WHERE chapter_row_id = :chapterRowId "
                    + "AND page_order = :pageOrder "
                    + "LIMIT 1"
    )
    SchoolBookChapterPageEntity getPageByOrder(
            long chapterRowId,
            int pageOrder
    );

    @Nullable
    @Query(
            "SELECT * "
                    + "FROM school_book_chapter_pages "
                    + "WHERE chapter_row_id = :chapterRowId "
                    + "AND page_order = :pageOrder "
                    + "AND parent_approved = 1 "
                    + "LIMIT 1"
    )
    SchoolBookChapterPageEntity getApprovedPageByOrder(
            long chapterRowId,
            int pageOrder
    );

    @NonNull
    @Query(
            "SELECT * "
                    + "FROM school_book_chapter_pages "
                    + "WHERE chapter_row_id = :chapterRowId "
                    + "ORDER BY page_order ASC"
    )
    List<SchoolBookChapterPageEntity> getPagesForChapter(
            long chapterRowId
    );

    @NonNull
    @Query(
            "SELECT * "
                    + "FROM school_book_chapter_pages "
                    + "WHERE chapter_row_id = :chapterRowId "
                    + "AND parent_approved = 1 "
                    + "ORDER BY page_order ASC"
    )
    List<SchoolBookChapterPageEntity>
    getApprovedPagesForChapter(
            long chapterRowId
    );

    @Query(
            "SELECT COUNT(*) "
                    + "FROM school_book_chapter_pages "
                    + "WHERE chapter_row_id = :chapterRowId"
    )
    int countPagesForChapter(
            long chapterRowId
    );

    @Query(
            "SELECT COUNT(*) "
                    + "FROM school_book_chapter_pages "
                    + "WHERE chapter_row_id = :chapterRowId "
                    + "AND parent_approved = 1"
    )
    int countApprovedPagesForChapter(
            long chapterRowId
    );

    @Query(
            "SELECT COALESCE(MAX(page_order), 0) "
                    + "FROM school_book_chapter_pages "
                    + "WHERE chapter_row_id = :chapterRowId"
    )
    int getMaximumPageOrder(
            long chapterRowId
    );

    @Query("SELECT * FROM school_book_chapter_pages WHERE chapter_page_row_id > :afterId ORDER BY chapter_page_row_id ASC LIMIT :limit")
    List<SchoolBookChapterPageEntity> getOcrUpgradeBatch(long afterId, int limit);

    @Query("UPDATE school_book_chapter_pages SET raw_ocr_text = :updated, updated_at = :now "
            + "WHERE chapter_page_row_id = :pageId AND chapter_row_id = :chapterId "
            + "AND raw_ocr_text = :previous AND persistent_page_image_path = :imagePath")
    int upgradeOcrIfUnchanged(long chapterId, long pageId, String imagePath,
                              String previous, String updated, long now);

    @Query("UPDATE school_book_chapter_pages SET raw_ocr_text = :raw, introduction_english = :ie, introduction_hindi = :ih, "
            + "explanation_english = :ee, explanation_hindi = :eh, key_points_english = :ke, key_points_hindi = :kh, "
            + "examples_english = :xe, examples_hindi = :xh, exercises_json = :exercises, "
            + "summary_english = :se, summary_hindi = :sh, updated_at = :now "
            + "WHERE chapter_page_row_id = :pageId AND chapter_row_id = :chapterId "
            + "AND raw_ocr_text = :previous AND persistent_page_image_path = :imagePath AND updated_at = :previousTime")
    int upgradePageContentIfUnchanged(long chapterId,long pageId,String imagePath,String previous,long previousTime,
            String raw,String ie,String ih,String ee,String eh,String ke,String kh,String xe,String xh,
            String exercises,String se,String sh,long now);

    @Query("UPDATE school_book_chapter_pages SET raw_ocr_text = :text, page_title = :title, updated_at = :updatedAt "
            + "WHERE chapter_page_row_id = :pageId AND chapter_row_id = :chapterId")
    int updateDigitalText(long chapterId, long pageId, @NonNull String title, @NonNull String text, long updatedAt);

    @Query(
            "UPDATE school_book_chapter_pages "
                    + "SET parent_approved = :approved, "
                    + "updated_at = :updatedAt "
                    + "WHERE chapter_page_row_id = :pageRowId"
    )
    int updateParentApproval(
            long pageRowId,
            boolean approved,
            long updatedAt
    );

    @Query(
            "UPDATE school_book_chapter_pages "
                    + "SET parent_approved = :approved, "
                    + "updated_at = :updatedAt "
                    + "WHERE chapter_row_id = :chapterRowId"
    )
    int updateAllPageApprovalsForChapter(
            long chapterRowId,
            boolean approved,
            long updatedAt
    );

    @Query(
            "DELETE FROM school_book_chapter_pages "
                    + "WHERE chapter_row_id = :chapterRowId"
    )
    int deletePagesForChapter(
            long chapterRowId
    );

    /**
     * केवल explicit Parent-confirmed replacement workflow में उपयोग करें।
     * Insert fail होने पर Room transaction delete को rollback कर देगा।
     */
    @Transaction
    default List<Long> replacePagesForChapter(
            long chapterRowId,
            @NonNull List<SchoolBookChapterPageEntity> pages
    ) {
        deletePagesForChapter(chapterRowId);
        return insertPages(pages);
    }
}
