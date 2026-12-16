package com.tridev.studysaathi.overlay;

import android.content.Context;
import android.provider.Settings;
import android.os.Build;

/** User-controlled overlay preference; platform permission remains mandatory. */
public final class FloatingAiPreference {
    private static final String PREFS = "study_ai_overlay_preferences";
    private static final String KEY = "universal_floating_enabled";
    private FloatingAiPreference() {}
    public static boolean hasPermission(Context context) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(context);
    }
    public static boolean enabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY, hasPermission(context));
    }
    public static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply();
        if (!enabled) StudyOverlayBubbleService.stop(context);
    }
}
