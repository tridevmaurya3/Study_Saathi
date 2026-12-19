package com.tridev.studysaathi.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.graphics.Typeface;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.tridev.studysaathi.R;
import com.tridev.studysaathi.data.local.entity.DoubtHistoryEntity;
import com.tridev.studysaathi.databinding.ItemDoubtHistoryBinding;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class DoubtHistoryAdapter extends RecyclerView.Adapter<
        DoubtHistoryAdapter.DoubtHistoryViewHolder> {

    private final List<DoubtHistoryEntity> historyItems;

    private final OnHistoryClickListener
            onHistoryClickListener;

    private final OnDeleteClickListener
            onDeleteClickListener;

    public DoubtHistoryAdapter(
            @NonNull List<DoubtHistoryEntity> historyItems,
            @NonNull OnHistoryClickListener onHistoryClickListener,
            @NonNull OnDeleteClickListener onDeleteClickListener
    ) {
        this.historyItems =
                new ArrayList<>(historyItems);

        this.onHistoryClickListener =
                onHistoryClickListener;

        this.onDeleteClickListener =
                onDeleteClickListener;
    }

    @NonNull
    @Override
    public DoubtHistoryViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        ItemDoubtHistoryBinding binding =
                ItemDoubtHistoryBinding.inflate(
                        LayoutInflater.from(
                                parent.getContext()
                        ),
                        parent,
                        false
                );

        return new DoubtHistoryViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(
            @NonNull DoubtHistoryViewHolder holder,
            int position
    ) {
        holder.bind(historyItems.get(position));
    }

    @Override
    public int getItemCount() {
        return historyItems.size();
    }

    public void submitList(
            @NonNull List<DoubtHistoryEntity> updatedItems
    ) {
        historyItems.clear();
        historyItems.addAll(updatedItems);
        notifyDataSetChanged();
    }

    public interface OnHistoryClickListener {

        void onHistoryClicked(
                @NonNull DoubtHistoryEntity historyItem
        );
    }

    public interface OnDeleteClickListener {

        void onDeleteClicked(
                @NonNull DoubtHistoryEntity historyItem
        );
    }

    class DoubtHistoryViewHolder
            extends RecyclerView.ViewHolder {

        private final ItemDoubtHistoryBinding binding;

        DoubtHistoryViewHolder(
                @NonNull ItemDoubtHistoryBinding binding
        ) {
            super(binding.getRoot());

            this.binding = binding;
        }

        void bind(
                @NonNull DoubtHistoryEntity historyItem
        ) {
            String subject = historyItem.getSubjectName();
            String chapter = historyItem.getChapterTitle();
            String title = subject + (chapter.isEmpty() ? "" : " • " + chapter);
            SpannableString heading = new SpannableString(title);
            if (!subject.isEmpty()) {
                heading.setSpan(new ForegroundColorSpan(binding.getRoot().getContext()
                        .getColor(R.color.ss_primary)), 0, subject.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                heading.setSpan(new StyleSpan(Typeface.BOLD), 0, subject.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            binding.textHistorySubject.setText(heading);
            binding.textHistoryQuestion.setText(historyItem.getQuestionText());
            bindAnswerPreview(historyItem.getAnswerText());

            binding.textHistoryDate.setText(
                    formatDate(historyItem.getCreatedAt())
            );

            binding.cardDoubtHistory.setOnClickListener(
                    view ->
                            onHistoryClickListener
                                    .onHistoryClicked(
                                            historyItem
                                    )
            );

            binding.buttonDeleteHistory.setOnClickListener(
                    view ->
                            onDeleteClickListener
                                    .onDeleteClicked(
                                            historyItem
                                    )
            );
        }

        // Saved text remains unchanged; extract existing metadata only for the compact preview.
        private void bindAnswerPreview(String answer) {
            String clean = com.tridev.studysaathi.data.ai.LearningDisplayText.plain(answer);
            List<String> lines = new ArrayList<>();
            for (String line : clean.split("\\r?\\n")) {
                if (!line.trim().isEmpty()) lines.add(line.trim());
            }
            String first = lines.isEmpty() ? "" : lines.get(0);
            boolean error = first.startsWith("Online Smart AI");
            binding.textHistoryError.setVisibility(error ? View.VISIBLE : View.GONE);
            binding.textHistoryError.setText(error ? first : "");
            String summary = error ? (lines.size() > 1 ? lines.get(1) : "") : first;
            String source = "";
            if (!error) {
                for (String line : lines) {
                    if (line.startsWith("✦ ") || line.startsWith("✓ ")
                            || line.startsWith("↻ ") || line.startsWith("● ")) {
                        source = line;
                        break;
                    }
                }
                if (summary.equals(source)) {
                    summary = lines.size() > 1 ? lines.get(1) : "";
                }
            }
            binding.textHistoryAnswer.setText(summary);
            binding.textHistoryAnswer.setVisibility(summary.isEmpty() ? View.GONE : View.VISIBLE);
            binding.textHistorySource.setText(source);
        }

        @NonNull
        private String formatDate(long createdAt) {
            if (createdAt <= 0L) {
                return binding.getRoot()
                        .getContext()
                        .getString(
                                R.string.saved_doubt
                        );
            }

            DateTimeFormatter formatter =
                    DateTimeFormatter.ofPattern(
                            "dd MMM yyyy, hh:mm a",
                            Locale.getDefault()
                    );

            return Instant.ofEpochMilli(createdAt)
                    .atZone(ZoneId.systemDefault())
                    .format(formatter);
        }
    }
}