package com.tridev.studysaathi.overlay;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import androidx.annotation.NonNull;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.local.entity.SchoolSubjectEntity;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterEntity;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;
import com.tridev.studysaathi.data.repository.SchoolSubjectRepository;
import com.tridev.studysaathi.data.repository.ChildSchoolBookChapterRepository;
import com.tridev.studysaathi.ui.CompactChatPopup;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** Universal-only scope; choosing a student never alters the app's active profile. */
final class UniversalStudyScopeBar extends LinearLayout {
    private final Field student, subject, chapter;
    private final LinearLayout first, second;
    private List<StudentProfileEntity> profiles = Collections.emptyList();
    private List<SchoolSubjectEntity> subjects = Collections.emptyList();
    private List<SchoolBookChapterEntity> chapters = Collections.emptyList();
    private OverlayStudyScope.Selection current = OverlayStudyScope.Selection.GENERAL;
    private Consumer<OverlayStudyScope.Selection> listener;
    private Consumer<String> error;
    private Runnable loading;
    private PopupWindow popup;
    private int generation;
    private boolean ready, enabled = true, twoRows;

    UniversalStudyScopeBar(Context context) {
        super(context);
        setOrientation(VERTICAL);
        first = new LinearLayout(context);
        second = new LinearLayout(context);
        addView(first, new LayoutParams(-1, -2));
        addView(second, new LayoutParams(-1, -2));
        student = new Field("Student", 0xffe9f1fd, 0xffb6cbea);
        subject = new Field("Subject", 0xffeaf7ef, 0xffb7dec8);
        chapter = new Field("Chapter", 0xfffdf6e7, 0xffe9d4aa);
        layoutFields(false);
        View divider = new View(context);
        divider.setBackgroundColor(0xffd3deeb);
        LayoutParams rule = new LayoutParams(-1, dp(1)); rule.topMargin = dp(7);
        addView(divider, rule);
        student.setOnClickListener(v -> chooseStudent());
        subject.setOnClickListener(v -> chooseSubject());
        chapter.setOnClickListener(v -> chooseChapter());
        updateFields();
    }

    void open(OverlayStudyScope.Selection requested, Consumer<OverlayStudyScope.Selection> changed,
              Consumer<String> failure, Runnable pending) {
        listener = changed; error = failure; loading = pending;
        ready = false; updateFields();
        final int token = ++generation;
        new StudentProfileRepository(getContext()).getAllProfiles(new StudentProfileRepository.ProfilesCallback() {
            @Override public void onSuccess(@NonNull List<StudentProfileEntity> values) {
                if (!UniversalScopePolicy.isCurrent(token, generation)) return;
                profiles = new ArrayList<>(values);
                StudentProfileEntity selected = null;
                for (StudentProfileEntity p : profiles)
                    if (p.getProfileId() == requested.profileId) selected = p;
                if (selected == null) {
                    fail("विद्यार्थी प्रोफ़ाइल उपलब्ध नहीं है।"); return;
                }
                loadStudent(selected.getProfileId(), requested);
            }
            @Override public void onError(@NonNull Exception e) { if (UniversalScopePolicy.isCurrent(token, generation)) fail("विद्यार्थी प्रोफ़ाइल लोड नहीं हो सकी।"); }
        });
    }

    void close() { generation++; ready = false; listener = null; dismissPopup(); }
    boolean isReady() { return ready; }
    OverlayStudyScope.Selection selection() { return current; }
    void setInteractionEnabled(boolean value) { enabled = value; updateFields(); if (!value) dismissPopup(); }
    private void dismissPopup() { if (popup != null) { popup.dismiss(); popup = null; } }

    private void loadStudent(long id, OverlayStudyScope.Selection requested) {
        ready = false;
        current = general(id);
        if (loading != null) loading.run();
        subjects = Collections.emptyList(); chapters = Collections.emptyList();
        updateFields();
        final int token = ++generation;
        new SchoolSubjectRepository(getContext()).getSubjectsForProfile(id, true,
                new SchoolSubjectRepository.SubjectsCallback() {
                    @Override public void onSuccess(@NonNull List<SchoolSubjectEntity> values) {
                        if (!UniversalScopePolicy.isCurrent(token, generation)) return;
                        subjects = new ArrayList<>();
                        SchoolSubjectEntity match = null;
                        for (SchoolSubjectEntity item : values) {
                            if (item.getProfileId() != id || !item.isAiTutorEnabled()) continue;
                            subjects.add(item);
                            if (item.getSubjectRowId() == requested.subjectId) match = item;
                        }
                        if (match != null) loadSubject(match, requested.chapterId);
                        else commit(general(id));
                    }
                    @Override public void onError(@NonNull Exception e) {
                        if (UniversalScopePolicy.isCurrent(token, generation)) fail("विषय लोड नहीं हो सके। विद्यार्थी फिर चुनें।");
                    }
                });
    }

    private void loadSubject(SchoolSubjectEntity item, long requestedChapter) {
        ready = false; chapters = Collections.emptyList();
        if (loading != null) loading.run();
        current = new OverlayStudyScope.Selection(current.profileId, item.getSubjectRowId(),
                item.getDisplayName(true), 0, "");
        updateFields();
        final int token = ++generation;
        new ChildSchoolBookChapterRepository(getContext()).getChildChaptersForSubject(item.getSubjectRowId(),
                new ChildSchoolBookChapterRepository.ChildChaptersCallback() {
                    @Override public void onSuccess(@NonNull ChildSchoolBookChapterRepository.ChildChapterResult result) {
                        if (!UniversalScopePolicy.isCurrent(token, generation)) return;
                        chapters = result.isAvailable() ? result.getChapters() : Collections.emptyList();
                        for (SchoolBookChapterEntity c : chapters) {
                            if (c.getChapterRowId() == requestedChapter) { commit(withChapter(c)); return; }
                        }
                        commit(current);
                    }
                    @Override public void onError(@NonNull Exception e) {
                        if (UniversalScopePolicy.isCurrent(token, generation)) fail("चैप्टर लोड नहीं हो सके। विषय फिर चुनें।");
                    }
                });
    }

    private void commit(OverlayStudyScope.Selection next) {
        current = next; ready = true; updateFields();
        if (listener != null) listener.accept(next);
    }
    private void fail(String message) { ready = false; updateFields(); if (error != null) error.accept(message); }
    private static OverlayStudyScope.Selection general(long id) {
        return new OverlayStudyScope.Selection(id, 0, "General Studies", 0, "");
    }
    private OverlayStudyScope.Selection withChapter(SchoolBookChapterEntity c) {
        return new OverlayStudyScope.Selection(current.profileId, current.subjectId, current.subject,
                c.getChapterRowId(), c.getDisplayTitle());
    }
    private void chooseStudent() {
        if (!enabled || profiles.isEmpty()) return;
        List<String> names = new ArrayList<>();
        for (StudentProfileEntity p : profiles) names.add(p.getStudentName() + " · " + p.getStudentClass());
        show(student, names, i -> {
            StudentProfileEntity p = profiles.get(i);
            if (!ready || p.getProfileId() != current.profileId) loadStudent(p.getProfileId(), general(p.getProfileId()));
        });
    }
    private void chooseSubject() {
        if (!enabled || current.profileId <= 0) return;
        List<String> names = new ArrayList<>(); names.add("All");
        for (SchoolSubjectEntity s : subjects) names.add(s.getDisplayName(true));
        show(subject, names, i -> {
            if (i == 0) { generation++; chapters = Collections.emptyList(); commit(general(current.profileId)); }
            else if (!ready || subjects.get(i-1).getSubjectRowId() != current.subjectId) loadSubject(subjects.get(i-1), 0);
        });
    }
    private void chooseChapter() {
        if (!enabled || !ready || chapters.isEmpty()) return;
        List<String> names = new ArrayList<>(); names.add("All");
        for (SchoolBookChapterEntity c : chapters) names.add(c.getDisplayTitle());
        show(chapter, names, i -> commit(i == 0 ?
                new OverlayStudyScope.Selection(current.profileId, current.subjectId, current.subject, 0, "") :
                withChapter(chapters.get(i-1))));
    }
    private void show(Field field, List<String> names, java.util.function.IntConsumer callback) {
        dismissPopup();
        popup = CompactChatPopup.show(field, getRootView(), names, Math.max(dp(80), getWidth()),
                i -> { if (enabled) callback.accept(i); });
    }
    private void updateFields() {
        String name = "—";
        for (StudentProfileEntity p : profiles)
            if (p.getProfileId() == current.profileId) { name = p.getStudentName(); break; }
        student.value.setText(name);
        subject.value.setText(current.subjectId == 0 ? "All" : current.subject);
        chapter.value.setText(current.chapterId == 0 ? "All" : current.chapter);
        student.setEnabled(enabled && !profiles.isEmpty());
        subject.setEnabled(enabled && current.profileId > 0 && !subjects.isEmpty());
        chapter.setEnabled(enabled && ready && !chapters.isEmpty());
        chapter.setAlpha(chapter.isEnabled() ? 1f : .7f);
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
        super.onSizeChanged(w,h,oldw,oldh);
        boolean narrow = UniversalScopePolicy.twoRows(Math.round(w / getResources().getDisplayMetrics().density));
        if (narrow != twoRows) post(() -> { boolean next = UniversalScopePolicy.twoRows(Math.round(getWidth() / getResources().getDisplayMetrics().density)); if (next != twoRows) layoutFields(next); });
    }
    private void layoutFields(boolean narrow) {
        twoRows = narrow;
        first.removeAllViews(); second.removeAllViews();
        if (narrow) first.addView(student, new LayoutParams(dp(144), -2));
        else addField(first, student, 1.15f, true);
        LinearLayout target = narrow ? second : first;
        addField(target, subject, 1, true); addField(target, chapter, 1, false);
        second.setVisibility(narrow ? VISIBLE : GONE);
        if (narrow) { LayoutParams p = (LayoutParams) second.getLayoutParams(); p.topMargin = dp(5); second.setLayoutParams(p); }
    }
    private void addField(LinearLayout row, Field field, float weight, boolean gap) {
        LayoutParams p = new LayoutParams(0, -2, weight); if (gap) p.rightMargin = dp(6);
        row.addView(field,p);
    }
    private int dp(int n) { return CompactChatPopup.dp(getContext(),n); }

    private final class Field extends LinearLayout {
        final TextView value;
        Field(String label, int fill, int stroke) {
            super(UniversalStudyScopeBar.this.getContext());
            setOrientation(VERTICAL);
            setBackground(CompactChatPopup.shape(getContext(),fill,Color.TRANSPARENT,7));
            setContentDescription(label);
            TextView caption = new TextView(getContext());
            caption.setText(label); caption.setTextSize(10); caption.setTextColor(0xff526980);
            caption.setPadding(dp(7),0,dp(7),0); caption.setIncludeFontPadding(false);
            LayoutParams cp = new LayoutParams(-1,dp(14)); cp.topMargin = dp(3); addView(caption,cp);
            LinearLayout row = new LinearLayout(getContext()); row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(7),0,dp(7),0);
            value = new TextView(getContext()); value.setTextSize(13); value.setTextColor(0xff253957);
            value.setSingleLine(true); value.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(value,new LayoutParams(0,dp(21),1));
            TextView arrow = new TextView(getContext()); arrow.setText("⌄"); arrow.setTextSize(15); arrow.setTextColor(0xff456081);
            row.addView(arrow,new LayoutParams(dp(14),dp(22))); addView(row,new LayoutParams(-1,-2));
            View bottom = new View(getContext()); bottom.setBackgroundColor(stroke);
            LayoutParams bp = new LayoutParams(-1,dp(1)); bp.leftMargin = dp(4); bp.rightMargin = dp(4); addView(bottom,bp);
            setFocusable(true);
        }
    }
}
