package com.tridev.studysaathi.ui.widget;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import com.tridev.studysaathi.data.ai.LearningDisplayText;

/** Shared native inline typography for the OCR, AI and history reading surfaces. */
public final class LearningTextSpans {
    private LearningTextSpans() {}
    public static CharSequence render(String source) {
        SpannableStringBuilder result = new SpannableStringBuilder();
        for (LearningDisplayText.Run run : LearningDisplayText.runs(source)) {
            int start=result.length(); result.append(run.text);
            if ((run.bold || run.italic) && result.length()>start)
                result.setSpan(new StyleSpan(run.bold ? Typeface.BOLD : Typeface.ITALIC),
                        start,result.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return result;
    }
}
