package com.tridev.studysaathi.data.ai;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.UUID;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SharedAiHistoryDeviceTest {
    private Context context;
    private SharedAiHistory history;
    private static final long STUDENT_A = 81;
    private static final long STUDENT_B = 82;

    @Before public void setup() {
        // Test APK context, never the student's target-app preferences.
        context = InstrumentationRegistry.getInstrumentation().getContext();
        clearFixture();
        history = new SharedAiHistory(context);
    }
    @After public void clearFixture() {
        if (context != null) context.getSharedPreferences(
                "study_ai_shared_sessions_v1", Context.MODE_PRIVATE).edit().clear().commit();
    }

    private JSONObject chat(long owner, long subject, long chapter, String subjectName,
                            String chapterName, String title) throws Exception {
        return new JSONObject().put("id", UUID.randomUUID().toString())
                .put("owner", owner).put("subjectId", subject).put("chapterId", chapter)
                .put("subject", subjectName).put("chapter", chapterName)
                .put("title", title).put("updated", System.currentTimeMillis());
    }

    @Test public void twoClientsShareHistoryAndIsolateProfilesAndChapters() throws Exception {
        JSONObject a = chat(STUDENT_A, 10, 20, "हिंदी", "बचपन", "पहला सवाल");
        JSONObject b = chat(STUDENT_A, 10, 21, "हिंदी", "वन्दना", "दूसरा सवाल");
        JSONObject c = chat(STUDENT_A, 11, 30, "संस्कृत", "वन्दना", "तीसरा सवाल");
        JSONObject d = chat(STUDENT_B, 10, 20, "हिंदी", "बचपन", "अन्य विद्यार्थी");
        for (JSONObject item : new JSONObject[]{a,b,c,d}) history.save(item);
        SharedAiHistory other = new SharedAiHistory(context);
        assertEquals(3, other.list(STUDENT_A, 0, 0, "", "", "").size());
        assertEquals(2, other.list(STUDENT_A, 10, 0, "हिंदी", "", "").size());
        assertEquals(1, other.list(STUDENT_A, 10, 20, "हिंदी", "बचपन", "").size());
        assertEquals(1, other.list(STUDENT_B, 0, 0, "", "", "").size());
        assertEquals(1, other.list(STUDENT_A, 0, 0, "", "", "तीसरा").size());
        assertTrue(other.list(STUDENT_A, 10, 99, "हिंदी", "अनुपलब्ध", "").isEmpty());
    }

    @Test public void pinRenameDeletePersistAndDeletedChatCannotReturn() throws Exception {
        JSONObject a = chat(STUDENT_A, 10, 20, "हिंदी", "बचपन", "पुराना नाम");
        JSONObject b = chat(STUDENT_A, 10, 20, "हिंदी", "बचपन", "दूसरा सवाल");
        history.save(a); history.save(b);
        SharedAiHistory other = new SharedAiHistory(context);
        a.put("title", "नया नाम").put("pinned", true);
        other.save(a);
        assertEquals(a.optString("id"), history.list(STUDENT_A, 0, 0, "", "", "").get(0).optString("id"));
        assertEquals(1, history.list(STUDENT_A, 0, 0, "", "", "नया नाम").size());
        other.delete(STUDENT_B, a.optString("id"));
        assertNotNull(history.get(a.optString("id")));
        other.delete(STUDENT_A, a.optString("id"));
        history.save(a);
        assertNull(history.get(a.optString("id")));
        assertTrue(history.isDeleted(a.optString("id")));
    }
}
