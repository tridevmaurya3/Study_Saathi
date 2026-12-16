package com.tridev.studysaathi.data.ai;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Device-local history index shared by the overlay and the in-app companion.
 * Each session is persisted separately, so writing one never overwrites other sessions.
 * Unowned legacy chats are not exposed under a different student.
 */
public final class SharedAiHistory {
    private final SharedPreferences prefs;
    public SharedAiHistory(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences("study_ai_shared_sessions_v1", Context.MODE_PRIVATE);
    }

    public synchronized void save(JSONObject session) {
        long owner = session.optLong("owner");
        String id = session.optString("id");
        if (owner <= 0 || id.isEmpty() || isDeleted(id)) return;
        JSONObject existing = get(id);
        if (existing != null && existing.optLong("owner") != owner) return;
        prefs.edit().putString("chat_" + id, session.toString()).apply();
    }
    public JSONObject get(String id) {
        String raw = prefs.getString("chat_" + id, null);
        if (raw == null) return null;
        try { return new JSONObject(raw); } catch (JSONException ignored) { return null; }
    }
    public synchronized void delete(long owner, String id) {
        JSONObject old = get(id);
        if (old != null && owner > 0 && old.optLong("owner") == owner)
            prefs.edit().remove("chat_" + id).putLong("deleted_" + id, owner).apply();
    }
    public List<JSONObject> list(long owner, long subjectId, long chapterId, String subject, String chapter, String search) {
        String q = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<JSONObject> result = new ArrayList<>();
        for (Object raw : prefs.getAll().values()) {
            if (!(raw instanceof String)) continue;
            try {
                JSONObject s = new JSONObject((String) raw);
                if (!SharedAiHistoryPolicy.matches(s.optLong("owner"), owner, s.optLong("subjectId"), s.optLong("chapterId"),
                        s.optString("subject"), s.optString("chapter"), subjectId, chapterId, subject, chapter)) continue;
                String text = s.optString("title") + " " + s.optString("subject") + " " + s.optString("chapter");
                if (text.toLowerCase(Locale.ROOT).contains(q)) result.add(s);
            } catch (JSONException ignored) { }
        }
        result.sort(Comparator.<JSONObject, Boolean>comparing(s -> s.optBoolean("pinned")).reversed()
                .thenComparing(Comparator.comparingLong((JSONObject s) -> s.optLong("updated")).reversed()));
        return result;
    }
    public static String dateGroup(long date) { return SharedAiHistoryPolicy.dateGroup(date); }
    public boolean isDeleted(String id) { return prefs.contains("deleted_" + id); }
}
