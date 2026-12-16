package com.tridev.studysaathi.overlay;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import android.graphics.Color;
import android.text.TextUtils;
import com.tridev.studysaathi.ui.CompactChatPopup;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.tridev.studysaathi.data.learning.DigitalChapterReference;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterEntity;
import com.tridev.studysaathi.data.local.entity.SchoolSubjectEntity;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.repository.ChildSchoolBookChapterRepository;
import com.tridev.studysaathi.data.repository.SchoolSubjectRepository;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Consumer;

public final class OverlayStudyScope extends LinearLayout {
    private final Spinner subjects;
    private final LinearLayout filters;
    private final Spinner chapters;
    private final TextView coverage;
    private final TextView apply;
    private List<SchoolSubjectEntity> subjectItems = Collections.emptyList();
    private List<SchoolBookChapterEntity> chapterItems = Collections.emptyList();
    private int generation;
    private int chapterGeneration;
    private long profileId;
    private long loadedSubject;
    private long preferredChapter;
    private Consumer<Selection> onApply;

    public OverlayStudyScope(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(0, dp(4), 0, dp(5));
        filters = new LinearLayout(context);
        filters.setOrientation(HORIZONTAL);
        subjects = addDropdown(filters, "Subject");
        chapters = addDropdown(filters, "Chapter");
        addView(filters, new LayoutParams(dp(238), -2));
        coverage = label("", 11);
        addView(coverage);
        coverage.setVisibility(GONE);

        LinearLayout actions = new LinearLayout(context);
        actions.setGravity(Gravity.END);
        TextView cancel = action("कैंसल", 0xffeef3fa);
        apply = action("चुनें", 0xff2454a7);
        apply.setTextColor(0xffffffff);
        actions.addView(cancel);
        actions.addView(apply);
        // Both history drawers apply changes as soon as a dropdown changes.
        // No second confirmation row is needed above Search.
        addView(actions);
        actions.setVisibility(GONE);
        cancel.setOnClickListener(view -> close());
        apply.setOnClickListener(view -> apply());
        setVisibility(GONE);
    }

    public void open(Selection selection, Consumer<Selection> listener) {
        close();
        onApply = listener;
        setVisibility(VISIBLE);
        subjects.setEnabled(false);
        apply.setEnabled(false);
        subjects.setOnItemSelectedListener(null);
        setOptions(subjects, Collections.singletonList("All"));
        resetChapters();
        setCoverage("विषय लोड हो रहे हैं…");
        int request = generation;
        new StudentProfileRepository(getContext()).getActiveProfile(
                new StudentProfileRepository.SingleProfileCallback() {
                    @Override public void onSuccess(@Nullable StudentProfileEntity profile) {
                        if (request != generation) return;
                        if (profile == null) {
                            setCoverage("विद्यार्थी प्रोफ़ाइल उपलब्ध नहीं है।");
                            return;
                        }
                        profileId = profile.getProfileId();
                        new SchoolSubjectRepository(getContext()).getSubjectsForProfile(profileId,
                                true, new SchoolSubjectRepository.SubjectsCallback() {
                                    @Override public void onSuccess(@NonNull List<SchoolSubjectEntity> items) {
                                        if (request != generation) return;
                                        bindSubjects(items, selection);
                                    }

                                    @Override public void onError(@NonNull Exception error) {
                                        showLoadError(request);
                                    }
                                });
                    }

                    @Override public void onError(@NonNull Exception error) {
                        showLoadError(request);
                    }
                });
    }

    private void showLoadError(int request) {
        if (request == generation) setCoverage("विषय लोड नहीं हो सके। फिर कोशिश करें।");
    }

    private void bindSubjects(List<SchoolSubjectEntity> items, Selection selected) {
        subjectItems = new ArrayList<>();
        for (SchoolSubjectEntity item : items) if (item.isAiTutorEnabled()) subjectItems.add(item);
        items = subjectItems;
        preferredChapter = selected.profileId == profileId ? selected.chapterId : 0;
        List<String> labels = new ArrayList<>();
        labels.add("All");
        int position = 0;
        for (SchoolSubjectEntity subject : items) {
            labels.add(subject.getDisplayName(true));
            if (selected.profileId == profileId && (subject.getSubjectRowId() == selected.subjectId || (selected.subjectId == 0 && subject.getDisplayName(true).equalsIgnoreCase(selected.subject)))) {
                position = labels.size() - 1;
            }
        }
        loadedSubject = -1;
        setOptions(subjects, labels);
        subjects.setSelection(position);
        subjects.setEnabled(true);
        listen(subjects, this::loadChapters);
        loadChapters(position);
    }

    private void loadChapters(int position) {
        if (position < 0 || position > subjectItems.size()) return;
        long id = position == 0 ? 0 : subjectItems.get(position - 1).getSubjectRowId();
        if (id == loadedSubject) return;
        loadedSubject = id;
        int request = ++chapterGeneration;
        long chapterToSelect = preferredChapter;
        preferredChapter = 0;
        resetChapters();
        apply.setEnabled(id == 0);
        setCoverage(id == 0 ? "" : "चैप्टर लोड हो रहे हैं…");
        if (id == 0) { notifySelection(); return; }
        new ChildSchoolBookChapterRepository(getContext()).getChildChaptersForSubject(id,
                new ChildSchoolBookChapterRepository.ChildChaptersCallback() {
                    @Override public void onSuccess(
                            @NonNull ChildSchoolBookChapterRepository.ChildChapterResult result) {
                        if (request != chapterGeneration) return;
                        chapterItems = result.isAvailable() ? result.getChapters() : Collections.emptyList();
                        List<String> labels = new ArrayList<>();
                        labels.add("All");
                        int selected = 0;
                        for (SchoolBookChapterEntity item : chapterItems) {
                            labels.add(item.getDisplayTitle());
                            if (item.getChapterRowId() == chapterToSelect) selected = labels.size() - 1;
                        }
                        setOptions(chapters, labels);
                        chapters.setSelection(selected);
                        chapters.setEnabled(!chapterItems.isEmpty());
                        setCoverage(chapterItems.isEmpty() ? "अभी कोई स्वीकृत चैप्टर उपलब्ध नहीं है।" : "");
                        apply.setEnabled(true);
                        listen(chapters, chapterPosition -> {
                            showCoverage(chapterPosition);
                            notifySelection();
                        });
                        if (selected > 0) showCoverage(selected);
                        notifySelection();
                    }

                    @Override public void onError(@NonNull Exception error) {
                        if (request != chapterGeneration) return;
                        setCoverage("चैप्टर लोड नहीं हो सके।");
                        apply.setEnabled(true);
                        notifySelection();
                    }
                });
    }

    private void showCoverage(int position) {
        if (position <= 0 || position > chapterItems.size()) {
            if (!chapterItems.isEmpty()) setCoverage("");
            return;
        }
        int request = chapterGeneration;
        setCoverage("डिजिटल पाठ जाँचा जा रहा है…");
        DigitalChapterReference.load(getContext(), chapterItems.get(position - 1).getChapterRowId(),
                new DigitalChapterReference.Callback() {
                    @Override public void onLoaded(DigitalChapterReference reference) {
                        if (!isCurrent()) return;
                        int count = reference.getReadablePageCount();
                        setCoverage(count > 0 ? "डिजिटल पाठ उपलब्ध · " + count + " पेज"
                                : reference.hasText() ? "डिजिटल पाठ उपलब्ध"
                                : "डिजिटल पाठ अभी उपलब्ध नहीं है।");
                    }

                    @Override public void onError(Exception error) {
                        if (isCurrent()) setCoverage("डिजिटल पाठ की उपलब्धता जाँची नहीं जा सकी।");
                    }

                    private boolean isCurrent() {
                        return request == chapterGeneration && chapters.getSelectedItemPosition() == position;
                    }
                });
    }

    private void resetChapters() {
        chapterItems = Collections.emptyList();
        chapters.setOnItemSelectedListener(null);
        setOptions(chapters, Collections.singletonList("All"));
        chapters.setEnabled(false);
    }

    private Selection selection() {
        int subject = subjects.getSelectedItemPosition();
        int chapter = chapters.getSelectedItemPosition();
        Selection selected = new Selection(profileId, 0, "General Studies", 0, "");
        if (subject > 0 && subject <= subjectItems.size()) {
            SchoolSubjectEntity item = subjectItems.get(subject - 1);
            SchoolBookChapterEntity section = chapter > 0 && chapter <= chapterItems.size()
                    ? chapterItems.get(chapter - 1) : null;
            selected = new Selection(profileId, item.getSubjectRowId(), item.getDisplayName(true),
                    section == null ? 0 : section.getChapterRowId(),
                    section == null ? "" : section.getDisplayTitle());
        }
        return selected;
    }

    private void notifySelection() {
        if (onApply != null && subjects.isEnabled() && apply.isEnabled()) onApply.accept(selection());
    }
    private void apply() {
        notifySelection();
    }

    public void close() {
        generation++;
        chapterGeneration++;
        onApply = null;
        setVisibility(GONE);
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int available = View.MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
        if (available > 0) filters.getLayoutParams().width = Math.min(dp(238), available);
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    private void setCoverage(String message) {
        coverage.setText(message); coverage.setVisibility(message.isEmpty() ? GONE : VISIBLE);
    }

    private Spinner addDropdown(LinearLayout row, String name) {
        LinearLayout group = new LinearLayout(getContext());
        group.setOrientation(VERTICAL);
        group.setBackground(CompactChatPopup.shape(getContext(), 0xffeaf1fa, Color.TRANSPARENT, 7));
        LayoutParams groupParams = new LayoutParams(0, -2, 1);
        groupParams.setMarginEnd(dp(6));
        row.addView(group, groupParams);
        TextView caption = label(name, 10);
        caption.setIncludeFontPadding(false);
        caption.setPadding(dp(7), dp(2), 0, 0);
        group.addView(caption, new LayoutParams(-1, dp(14)));
        FrameLayout control = new FrameLayout(getContext());
        Spinner spinner = new Spinner(getContext(), Spinner.MODE_DROPDOWN);
        spinner.setContentDescription(name);
        spinner.setBackgroundColor(Color.TRANSPARENT);
        spinner.setPadding(dp(3), 0, dp(17), 0);
        spinner.setPopupBackgroundDrawable(CompactChatPopup.shape(getContext(), 0xfffbfdff, 0xffc8d9ee, 9));
        control.addView(spinner, new FrameLayout.LayoutParams(-1, -1));
        TextView arrow = label("⌄", 14);
        arrow.setGravity(Gravity.CENTER);
        control.addView(arrow, new FrameLayout.LayoutParams(dp(18), -1, Gravity.END));
        group.addView(control, new LayoutParams(-1, dp(23)));
        View bottom = new View(getContext()); bottom.setBackgroundColor(0xffc1d2e8);
        LayoutParams bp = new LayoutParams(-1,dp(1)); bp.leftMargin = dp(4); bp.rightMargin = dp(4);
        group.addView(bottom,bp);
        return spinner;
    }

    private void setOptions(Spinner spinner, List<String> items) {
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(getContext(),
                android.R.layout.simple_spinner_item, items) {
            @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
                TextView item = label(getItem(position), 13);
                item.setSingleLine(true); item.setEllipsize(TextUtils.TruncateAt.END);
                item.setGravity(Gravity.CENTER_VERTICAL); item.setPadding(dp(4), 0, 0, 0);
                return item;
            }
            @Override public View getDropDownView(int position, View convertView, android.view.ViewGroup parent) {
                TextView item = label(getItem(position), 13);
                item.setSingleLine(true); item.setEllipsize(TextUtils.TruncateAt.END);
                item.setGravity(Gravity.CENTER_VERTICAL);
                item.setPadding(dp(8), 0, dp(8), 0); item.setMinHeight(dp(36));
                return item;
            }
        };
        spinner.setAdapter(adapter);
    }

    private static void listen(Spinner spinner, IntConsumer listener) {
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                listener.accept(position);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
    }

    private TextView action(String value, int color) {
        TextView label = label(value, 12);
        label.setGravity(Gravity.CENTER);
        label.setPadding(dp(10), dp(5), dp(10), dp(5));
        label.setBackground(shape(color));
        LayoutParams params = new LayoutParams(-2, dp(33));
        params.setMarginStart(dp(5));
        label.setLayoutParams(params);
        return label;
    }

    private TextView label(String value, int size) {
        TextView label = new TextView(getContext());
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(0xff253957);
        return label;
    }

    private GradientDrawable shape(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(11));
        shape.setStroke(dp(1), 0xffcbdcf1);
        return shape;
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    public static final class Selection {
        public static final Selection GENERAL = new Selection(0, 0, "General Studies", 0, "");
        public final long profileId;
        public final long subjectId;
        public final String subject;
        public final long chapterId;
        public final String chapter;

        public Selection(long profileId, long subjectId, String subject, long chapterId, String chapter) {
            this.profileId = profileId;
            this.subjectId = subjectId;
            this.subject = subject;
            this.chapterId = chapterId;
            this.chapter = chapter;
        }

        public String label() {
            if (subjectId == 0) return "विषय / चैप्टर ▾";
            return subject + (chapterId > 0 ? " › " + chapter : "") + " ▾";
        }

        public boolean matches(Selection other) {
            return profileId == other.profileId && subjectId == other.subjectId
                    && chapterId == other.chapterId;
        }

        public JSONObject toJson() throws JSONException {
            return new JSONObject().put("profile", profileId).put("subjectId", subjectId)
                    .put("subject", subject).put("chapterId", chapterId).put("chapter", chapter);
        }

        public static Selection fromJson(@Nullable JSONObject json) {
            if (json == null) return GENERAL;
            return new Selection(json.optLong("profile"), json.optLong("subjectId"),
                    json.optString("subject"), json.optLong("chapterId"), json.optString("chapter"));
        }
    }
}
