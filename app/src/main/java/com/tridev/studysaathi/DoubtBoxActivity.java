package com.tridev.studysaathi;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.Gravity;
import android.text.TextUtils;
import android.widget.AbsListView;
import android.widget.TextView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.ListPopupWindow;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.tridev.studysaathi.data.local.entity.SchoolBookChapterEntity;
import com.tridev.studysaathi.data.local.entity.SchoolSubjectEntity;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.repository.ChildSchoolBookChapterRepository;
import com.tridev.studysaathi.data.repository.SchoolSubjectRepository;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Consumer;

public final class DoubtBoxActivity extends CompactStudyToolActivity {
    private static final class Doubt {
        final String question;
        final String subject;
        final String chapter;
        final boolean solved;

        Doubt(String question, String subject, String chapter, boolean solved) {
            this.question = question;
            this.subject = subject;
            this.chapter = chapter;
            this.solved = solved;
        }
    }
    private final List<Doubt> doubts = new ArrayList<>();
    private final List<SchoolSubjectEntity> subjects = new ArrayList<>();
    private SharedPreferences storage;
    private String key;
    private String subjectFilter = "";
    private String chapterFilter = "";
    private boolean solvedOnly;
    private boolean loaded;
    private String status = "Loading your subjects…";
    private LinearLayout cards;
    private MaterialButton addDoubt, openTab, solvedTab;
    private DropdownField subjectButton, chapterButton;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            subjectFilter = state.getString("subject", "");
            chapterFilter = state.getString("chapter", "");
            solvedOnly = state.getBoolean("solved");
        }
        openPage("Doubt Box", false);
        storage = getSharedPreferences("student_doubts", MODE_PRIVATE);
        addDoubt = softButton("+ Add Doubt", R.color.ss_purple_soft, R.color.ss_purple_border, R.color.ss_purple_ink);
        addDoubt.setOnClickListener(v -> showForm());
        LinearLayout headline = row();
        headline.setGravity(Gravity.CENTER_VERTICAL);
        headline.addView(label("Doubt Box", 22, true), new LinearLayout.LayoutParams(0, -2, 1));
        headline.addView(addDoubt, new LinearLayout.LayoutParams(dp(125), dp(44)));
        add(content, headline);
        subjectButton = new DropdownField("Subject", "All Subjects");
        subjectButton.setOnClickListener(v -> options(subjectButton, filterValues(true), value -> {
            subjectFilter = value.equals("All Subjects") ? "" : value;
            chapterFilter = "";
            render();
        }));
        chapterButton = new DropdownField("Chapter", "All Chapters");
        chapterButton.setOnClickListener(v -> options(chapterButton, filterValues(false), value -> {
            chapterFilter = value.equals("All Chapters") ? "" : value;
            render();
        }));
        LinearLayout filters = row();
        split(filters, subjectButton, chapterButton);
        add(content, filters);
        LinearLayout tabs = row();
        openTab = softButton("Open", R.color.ss_yellow_soft, R.color.ss_yellow_border, R.color.ss_warning);
        solvedTab = softButton("Solved", R.color.ss_green_soft, R.color.ss_green_border, R.color.ss_success);
        openTab.setOnClickListener(v -> { solvedOnly = false; render(); });
        solvedTab.setOnClickListener(v -> { solvedOnly = true; render(); });
        split(tabs, openTab, solvedTab);
        add(content, tabs);
        cards = column();
        add(content, cards);
        render();
        new StudentProfileRepository(this).getActiveProfile(new StudentProfileRepository.SingleProfileCallback() {
            @Override public void onSuccess(StudentProfileEntity profile) {
                if (isDestroyed() || isFinishing()) return;
                if (profile == null) {
                    fail("Create a student profile to save doubts.");
                    return;
                }
                key = "profile_" + profile.getProfileId();
                if (read()) loadSubjects(profile.getProfileId());
            }
            @Override public void onError(@NonNull Exception error) {
                fail("Student profile could not be loaded.");
            }
        });
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("subject", subjectFilter);
        out.putString("chapter", chapterFilter);
        out.putBoolean("solved", solvedOnly);
    }

    private void loadSubjects(long profileId) {
        new SchoolSubjectRepository(this).getSubjectsForProfile(profileId, true,
                new SchoolSubjectRepository.SubjectsCallback() {
                    @Override public void onSuccess(@NonNull List<SchoolSubjectEntity> result) {
                        if (isDestroyed() || isFinishing()) return;
                        for (SchoolSubjectEntity subject : result) {
                            if (subject.isEnabled() && !subjectName(subject).trim().isEmpty()) subjects.add(subject);
                        }
                        loaded = true;
                        status = subjects.isEmpty() ? "Add a subject to start saving doubts." : "";
                        render();
                    }
                    @Override public void onError(@NonNull Exception error) {
                        loaded = true;
                        fail("Subjects could not be loaded.");
                    }
                });
    }

    private void fail(String message) {
        if (isDestroyed() || isFinishing()) return;
        status = message;
        render();
    }

    private static String subjectName(SchoolSubjectEntity subject) {
        String english = subject.getSubjectNameEnglish();
        if (english != null && !english.trim().isEmpty()) return english.trim();
        String hindi = subject.getSubjectNameHindi();
        return hindi == null ? "" : hindi.trim();
    }

    private boolean read() {
        try {
            JSONArray entries = new JSONArray(storage.getString(key, "[]"));
            for (int i = 0; i < entries.length(); i++) {
                JSONObject item = entries.getJSONObject(i);
                doubts.add(new Doubt(item.getString("question"), item.getString("subject"),
                        item.getString("chapter"), item.getBoolean("solved")));
            }
            return true;
        } catch (JSONException error) {
            fail("Saved doubts could not be loaded.");
            return false;
        }
    }

    private void save() {
        JSONArray entries = new JSONArray();
        for (Doubt doubt : doubts) {
            try {
                JSONObject entry = new JSONObject();
                entry.put("question", doubt.question);
                entry.put("subject", doubt.subject);
                entry.put("chapter", doubt.chapter);
                entry.put("solved", doubt.solved);
                entries.put(entry);
            } catch (JSONException error) {
                throw new IllegalStateException(error);
            }
        }
        storage.edit().putString(key, entries.toString()).apply();
        render();
    }

    private List<String> filterValues(boolean bySubject) {
        LinkedHashSet<String> values = new LinkedHashSet<>();
        values.add(bySubject ? "All Subjects" : "All Chapters");
        for (Doubt doubt : doubts) {
            if (bySubject) values.add(doubt.subject);
            else if (!doubt.chapter.isEmpty()
                    && (subjectFilter.isEmpty() || subjectFilter.equals(doubt.subject))) {
                values.add(doubt.chapter);
            }
        }
        return new ArrayList<>(values);
    }

    private void render() {
        addDoubt.setEnabled(loaded && !subjects.isEmpty());
        subjectButton.setValue(subjectFilter.isEmpty() ? "All Subjects" : subjectFilter);
        chapterButton.setValue(chapterFilter.isEmpty() ? "All Chapters" : chapterFilter);
        paintSoftButton(openTab, R.color.ss_yellow_soft, R.color.ss_yellow_border, R.color.ss_warning, !solvedOnly);
        paintSoftButton(solvedTab, R.color.ss_green_soft, R.color.ss_green_border, R.color.ss_success, solvedOnly);
        openTab.setSelected(!solvedOnly);
        solvedTab.setSelected(solvedOnly);
        cards.removeAllViews();
        if (!status.isEmpty()) add(cards, label(status, 14, false));
        for (int index = 0; index < doubts.size(); index++) {
            Doubt doubt = doubts.get(index);
            if (doubt.solved == solvedOnly
                    && (subjectFilter.isEmpty() || subjectFilter.equals(doubt.subject))
                    && (chapterFilter.isEmpty() || chapterFilter.equals(doubt.chapter))) {
                add(cards, card(doubt, index));
            }
        }
        if (cards.getChildCount() == 0) {
            add(cards, label(solvedOnly ? "No solved doubts." : "No open doubts.", 14, false));
        }
    }

    private View card(Doubt doubt, int index) {
        LinearLayout card = column();
        card.setPadding(dp(10), dp(8), dp(10), dp(4));
        card.setBackground(panel(R.color.ss_purple_soft, R.color.ss_purple_border, 19));
        add(card, label(doubt.question, 17, true));
        add(card, label(doubt.subject + (doubt.chapter.isEmpty() ? "" : " • " + doubt.chapter), 13, false));
        MaterialButton ask = softButton("Ask Study Saathi", R.color.ss_blue_soft, R.color.ss_blue_border, R.color.ss_primary);
        ask.setOnClickListener(v -> {
            Intent intent = new Intent(this, AskStudySaathiActivity.class);
            intent.putExtra(AskStudySaathiActivity.EXTRA_PREFILL_SUBJECT, doubt.subject);
            intent.putExtra(AskStudySaathiActivity.EXTRA_PREFILL_CHAPTER, doubt.chapter);
            intent.putExtra(AskStudySaathiActivity.EXTRA_PREFILL_QUESTION, doubt.question);
            startActivity(intent);
        });
        MaterialButton solve = doubt.solved
                ? softButton("Reopen", R.color.ss_yellow_soft, R.color.ss_yellow_border, R.color.ss_warning)
                : softButton("Mark Solved", R.color.ss_green_soft, R.color.ss_green_border, R.color.ss_success);
        solve.setOnClickListener(v -> {
            doubts.set(index, new Doubt(doubt.question, doubt.subject, doubt.chapter, !doubt.solved));
            save();
        });
        LinearLayout actions = row();
        split(actions, ask, solve);
        add(card, actions);
        return card;
    }

    private void showForm() {
        new AddDoubtForm().show();
    }

    private final class AddDoubtForm {
        final LinearLayout body = column();
        final DropdownField subject = new DropdownField("Subject", "Select");
        final DropdownField chapter = new DropdownField("Chapter", "No chapter");
        final EditText question = new EditText(DoubtBoxActivity.this);
        final BottomSheetDialog dialog;
        SchoolSubjectEntity selected;
        List<String> chapters = List.of("No chapter");
        String chapterName = "";

        AddDoubtForm() {
            add(body, label("Add Doubt", 20, true));
            add(body, subject);
            add(body, chapter);
            chapter.setEnabled(false);
            question.setHint("Write your question");
            question.setMinLines(2);
            question.setMaxLines(5);
            question.setTextSize(15);
            question.setGravity(android.view.Gravity.TOP);
            question.setBackground(panel(R.color.ss_surface, R.color.ss_blue_border, 15));
            question.setPadding(dp(10), dp(8), dp(10), dp(8));
            add(body, question);
            MaterialButton cancel = softButton("Cancel", R.color.ss_red_soft, R.color.ss_red_border, R.color.ss_error);
            MaterialButton save = softButton("Save Doubt", R.color.ss_green_soft, R.color.ss_green_border, R.color.ss_success);
            save.setEnabled(false);
            LinearLayout actions = row();
            split(actions, cancel, save);
            add(body, actions);
            dialog = sheet(body);
            cancel.setOnClickListener(v -> dialog.dismiss());
            save.setOnClickListener(v -> saveDoubt());
            subject.setOnClickListener(v -> {
                List<String> names = new ArrayList<>();
                for (SchoolSubjectEntity item : subjects) names.add(subjectName(item));
                showOptions(subject, names, index -> {
                    chooseSubject(subjects.get(index));
                    save.setEnabled(true);
                });
            });
            chapter.setOnClickListener(v -> showOptions(chapter, chapters, index -> {
                chapterName = index == 0 ? "" : chapters.get(index);
                chapter.setValue(chapters.get(index));
            }));
        }

        void show() {
            dialog.show();
        }

        void chooseSubject(SchoolSubjectEntity item) {
            selected = item;
            subject.setValue(subjectName(item));
            chapterName = "";
            chapter.setValue("Loading…");
            chapter.setEnabled(false);
            new ChildSchoolBookChapterRepository(DoubtBoxActivity.this).getChildChaptersForSubject(
                    item.getSubjectRowId(), new ChildSchoolBookChapterRepository.ChildChaptersCallback() {
                        @Override public void onSuccess(@NonNull ChildSchoolBookChapterRepository.ChildChapterResult result) {
                            if (!dialog.isShowing() || selected != item) return;
                            List<String> choices = new ArrayList<>();
                            choices.add("No chapter");
                            for (SchoolBookChapterEntity entry : result.getChapters()) {
                                if (entry.isReadyForChildMode()) choices.add(entry.getDisplayTitle());
                            }
                            chapters = choices;
                            chapter.setValue("No chapter");
                            chapter.setEnabled(true);
                        }
                        @Override public void onError(@NonNull Exception error) {
                            if (!dialog.isShowing() || selected != item) return;
                            chapter.setValue("Could not load");
                        }
                    });
        }

        void saveDoubt() {
            String text = question.getText().toString().trim();
            if (text.isEmpty()) {
                question.setError("Enter a question");
                return;
            }
            doubts.add(0, new Doubt(text, subjectName(selected), chapterName, false));
            solvedOnly = false;
            subjectFilter = "";
            chapterFilter = "";
            save();
            dialog.dismiss();
        }
    }

    private void options(DropdownField anchor, List<String> values, Consumer<String> selected) {
        showOptions(anchor, values, index -> selected.accept(values.get(index)));
    }

    private void showOptions(DropdownField anchor, List<String> values, java.util.function.IntConsumer selected) {
        ListPopupWindow popup = new ListPopupWindow(this);
        popup.setAnchorView(anchor);
        popup.setWidth(anchor.getWidth());
        popup.setModal(true);
        popup.setBackgroundDrawable(getDrawable(R.drawable.bg_professional_dropdown_popup));
        final String current = anchor.getValue();
        popup.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, values) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                String value = getItem(position);
                boolean checked = current.equals(value);
                LinearLayout option = row();
                option.setGravity(Gravity.CENTER_VERTICAL);
                option.setLayoutParams(new AbsListView.LayoutParams(-1, dp(40)));
                option.setPadding(dp(8), 0, dp(8), 0);
                if (checked) option.setBackground(panel(R.color.ss_blue_soft, R.color.ss_blue_soft, 8));
                TextView name = label(value, 13, false);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                if (checked) name.setTextColor(getColor(R.color.ss_primary));
                option.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
                if (checked) {
                    TextView tick = label("✓", 14, true);
                    tick.setTextColor(getColor(R.color.ss_primary));
                    option.addView(tick);
                }
                return option;
            }
        });
        anchor.setExpanded(true);
        popup.setOnDismissListener(() -> anchor.setExpanded(false));
        popup.setOnItemClickListener((parent, view, position, id) -> {
            popup.dismiss();
            selected.accept(position);
        });
        popup.show();
    }
}

