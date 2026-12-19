package com.tridev.studysaathi.ui.widget;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.tridev.studysaathi.R;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.UUID;

/** Per-answer actions for the main Ask screen, scoped to the active student. */
public final class AskAnswerActions {
    private static final String PREFS = "ask_answer_actions_v1";
    private AskAnswerActions() {}

    public static void bind(View card, long owner, long subject, long chapter,
                            String question, String answer) {
        Context context = card.getContext();
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String key = owner + ":" + UUID.nameUUIDFromBytes(
                (subject + "\n" + chapter + "\n" + question + "\n" + answer).getBytes(StandardCharsets.UTF_8));
        String title = "Study Saathi AI";
        String body = answer;
        int newline = answer.indexOf('\n');
        if (answer.startsWith("🎯 ") && newline > 0) {
            title = answer.substring(0, newline).trim();
            body = answer.substring(newline).trim();
        }
        ((TextView) card.findViewById(R.id.textAnswerActionHeading)).setText(title);
        ((TextView) card.findViewById(R.id.textConversationAnswer)).setText(body);
        ImageButton copy = card.findViewById(R.id.buttonAnswerCopy);
        ImageButton share = card.findViewById(R.id.buttonAnswerShare);
        ImageButton like = card.findViewById(R.id.buttonAnswerLike);
        ImageButton important = card.findViewById(R.id.buttonAnswerImportant);
        copy.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("Study Saathi", answer));
                Snackbar.make(card, "Answer copied", Snackbar.LENGTH_SHORT).show();
            }
        });
        share.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, question + "\n\n" + answer);
            try { context.startActivity(Intent.createChooser(intent, "Share answer")); }
            catch (RuntimeException e) { Snackbar.make(card, "Share unavailable", Snackbar.LENGTH_SHORT).show(); }
        });
        Runnable refresh = () -> {
            paint(like, prefs.getBoolean("like:" + key, false), R.drawable.ic_ask_like, R.drawable.ic_ask_like_selected, "Like answer", "Unlike answer");
            paint(important, prefs.contains("important:" + key), R.drawable.ic_ask_important, R.drawable.ic_ask_important_selected, "Mark important", "Remove important");
        };
        like.setEnabled(owner > 0);
        important.setEnabled(owner > 0);
        like.setOnClickListener(v -> {
            boolean value = !prefs.getBoolean("like:" + key, false);
            prefs.edit().putBoolean("like:" + key, value).apply();
            refresh.run();
        });
        important.setOnClickListener(v -> {
            if (prefs.contains("important:" + key)) {
                prefs.edit().remove("important:" + key).apply();
                Snackbar.make(card, "Removed from Important answers", Snackbar.LENGTH_SHORT).show();
            } else {
                try {
                    JSONObject record = new JSONObject().put("question", question).put("answer", answer)
                            .put("time", System.currentTimeMillis());
                    prefs.edit().putString("important:" + key, record.toString()).apply();
                    Snackbar.make(card, "Saved to Important answers", Snackbar.LENGTH_SHORT).show();
                } catch (org.json.JSONException e) {
                    Snackbar.make(card, "Could not save answer", Snackbar.LENGTH_SHORT).show();
                }
            }
            refresh.run();
        });
        important.setOnLongClickListener(v -> { showImportant(context, owner); return true; });
        refresh.run();
    }

    private static void paint(ImageButton button, boolean selected, int outline, int filled,
                              String normal, String active) {
        button.setImageResource(selected ? filled : outline);
        button.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(button.getContext(),
                selected ? R.color.ss_primary : R.color.ss_text_secondary)));
        button.setContentDescription(selected ? active : normal);
        button.setSelected(selected);
    }

    public static void showImportant(Context context, long owner) {
        if (owner <= 0) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        ArrayList<JSONObject> items = new ArrayList<>();
        for (java.util.Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (!entry.getKey().startsWith("important:" + owner + ":") || !(entry.getValue() instanceof String)) continue;
            try { items.add(new JSONObject((String) entry.getValue())); }
            catch (org.json.JSONException ignored) {}
        }
        items.sort((a,b) -> Long.compare(b.optLong("time"), a.optLong("time")));
        if (items.isEmpty()) {
            new MaterialAlertDialogBuilder(context).setTitle("Important answers")
                    .setMessage("No important answers saved yet.").setPositiveButton("Close", null).show();
            return;
        }
        String[] labels = new String[items.size()];
        for (int i=0;i<items.size();i++) labels[i] = items.get(i).optString("question");
        new MaterialAlertDialogBuilder(context).setTitle("Important answers")
                .setItems(labels, (dialog, index) -> new MaterialAlertDialogBuilder(context)
                        .setTitle(items.get(index).optString("question"))
                        .setMessage(LearningTextSpans.render(com.tridev.studysaathi.data.ai.LearningDisplayText.clean(items.get(index).optString("answer"))))
                        .setPositiveButton("Close", null).show())
                .setNegativeButton("Close", null).show();
    }
}
