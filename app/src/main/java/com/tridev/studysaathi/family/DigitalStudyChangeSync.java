package com.tridev.studysaathi.family;

import android.content.Context;
import android.util.AtomicFile;
import androidx.annotation.NonNull;
import androidx.room.InvalidationTracker;
import androidx.work.*;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.tridev.studysaathi.data.local.database.StudySaathiDatabase;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ArrayList;
import java.util.function.BooleanSupplier;
import java.util.Set;
import java.util.concurrent.*;

/**
 * Phase 4D2 debug-only source wakeups. No educational payload or credential is stored here.
 * Room remains the durable source; WorkManager retains network-constrained work, and
 * the existing periodic worker reconciles missed process events and unchanged receipts.
 */
public final class DigitalStudyChangeSync {
    private static final Object LOCK = new Object();
    private static final long DEBOUNCE_MS = 1500;
    private static final ScheduledExecutorService EVENTS = Executors.newSingleThreadScheduledExecutor();
    private static ScheduledFuture<?> pending;
    private static boolean observing;
    private DigitalStudyChangeSync() {}

    private static File directory(Context c) {
        return new File(c.getNoBackupFilesDir(), "digital_study_event_grants_v1");
    }

    private static File file(Context c, String key) {
        if (!key.matches("digital-study-[a-f0-9]{64}")) throw new IllegalArgumentException("Invalid work key");
        return new File(directory(c), key);
    }

    static void enable(Context c, String key, Data data) {
        if (!DigitalStudyIntegrationSession.configured()) throw new IllegalStateException("Debug integration required");
        synchronized (LOCK) {
            File dir = directory(c);
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("Cannot store event consent");
            try {
                write(file(c, key), identity(data));
            } catch (Exception e) {
                throw new IllegalStateException("Cannot persist event consent", e);
            }
        }
        start(c, false);
    }

    private static JSONObject identity(Data data) throws Exception {
        JSONObject json = new JSONObject();
        for (String field : new String[]{"project", "owner", "default_uid", "link"})
            json.put(field, data.getString(field));
        json.put("profile", data.getLong("profile", -1));
        json.put("created", data.getLong("created", -1));
        return json;
    }

    private static JSONObject readJson(File entry) throws Exception {
        return new JSONObject(new String(new AtomicFile(entry).readFully(), StandardCharsets.UTF_8));
    }

    private static void write(File entry, JSONObject json) throws Exception {
        AtomicFile atomic = new AtomicFile(entry);
        FileOutputStream out = null;
        try {
            out = atomic.startWrite();
            out.write(json.toString().getBytes(StandardCharsets.UTF_8));
            atomic.finishWrite(out);
        } catch (Exception e) {
            if (out != null) atomic.failWrite(out);
            throw e;
        }
    }

    /** Cached server-verified scope is only a local staging hint; never authorizes publication.
     * A missing/paused subscription is not recreated by an in-flight network worker. */
    static void rememberVerified(Context c, Data data, String student, List<?> scopes) {
        synchronized (LOCK) {
            try {
                File entry = file(c, DigitalStudySyncWorker.key(data.getString("project"), data.getString("owner"), data.getString("link")));
                if (!entry.exists() || !read(entry).equals(data) || !matches(c, data)) return;
                JSONObject existing = readJson(entry);
                if (student.equals(existing.optString("verified_student", "")) &&
                        scopes.contains("profile") == existing.optBoolean("verified_profile") &&
                        scopes.contains("progress") == existing.optBoolean("verified_progress")) return;
                JSONObject json = identity(data);
                json.put("verified_student", student);
                json.put("verified_profile", scopes.contains("profile"));
                json.put("verified_progress", scopes.contains("progress"));
                write(entry, json);
            } catch (Exception ignored) {
                // No cached authorization: online worker remains authoritative.
            }
        }
    }

    static void forgetVerified(Context c, Data data) {
        synchronized (LOCK) {
            try {
                File entry = file(c, DigitalStudySyncWorker.key(data.getString("project"), data.getString("owner"), data.getString("link")));
                if (entry.exists() && read(entry).equals(data)) write(entry, identity(data));
            } catch (Exception ignored) { }
        }
    }

    /** Load only an exact, previously verified subscription. No network call or remote write. */
    static boolean captureLocal(Context c, Data data, BooleanSupplier stopped) throws Exception {
        synchronized (DigitalStudySyncWorker.CAPTURE_LOCK) {
            String project = data.getString("project"), owner = data.getString("owner"), link = data.getString("link");
            File entry = file(c, DigitalStudySyncWorker.key(project, owner, link));
            String student;
            List<String> scopes;
            synchronized (LOCK) {
                if (stopped.getAsBoolean() || !entry.exists() || !read(entry).equals(data) || !matches(c, data)) return true;
                JSONObject proof = readJson(entry);
                student = proof.optString("verified_student", "");
                scopes = verifiedScopes(proof.optBoolean("verified_profile"), proof.optBoolean("verified_progress"));
            }
            if (!DigitalStudyPairingRepository.validId(student) || scopes.isEmpty()) return true;
            long profile = data.getLong("profile", -1), created = data.getLong("created", -1);
            if (!student.equals(new DigitalStudyIdentityStore(c).studentId(DigitalStudyReleaseFixture.namespace(project,owner,DigitalStudyIntegrationSession.releaseTestBuild()), profile, created))) return true;
            try (DigitalStudyOutbox queue = new DigitalStudyOutbox(c)) {
                return DigitalStudySyncWorker.capture(c, project, owner, data.getString("default_uid"), student, profile, created, scopes,
                        () -> stopped.getAsBoolean() || !matches(c, data),
                        (record, table, row) -> {
                            // Hold the consent lock only for one snapshot. Pause can interrupt a bulk scan.
                            synchronized (LOCK) {
                                try {
                                    if (stopped.getAsBoolean() || !entry.exists() || !read(entry).equals(data) || !matches(c, data)) return false;
                                    JSONObject current = readJson(entry);
                                    if (!student.equals(current.optString("verified_student", "")) ||
                                            !scopes.equals(verifiedScopes(current.optBoolean("verified_profile"), current.optBoolean("verified_progress")))) return false;
                                } catch (Exception e) { return false; }
                                if (row == null) queue.captureDeletion(project, owner, link, student, record, table);
                                else queue.capture(project, owner, link, student, record, "", table, row);
                                return true;
                            }
                        });
            }
        }
    }

    static List<String> verifiedScopes(boolean profile, boolean progress) {
        List<String> scopes = new ArrayList<>();
        if (profile) scopes.add("profile");
        if (progress) scopes.add("progress");
        return scopes;
    }

    static void disable(Context c, String key) {
        synchronized (LOCK) { new AtomicFile(file(c, key)).delete(); }
    }

    static void disableAll(Context c) {
        synchronized (LOCK) {
            File[] entries = directory(c).listFiles();
            if (entries != null) for (File entry : entries) new AtomicFile(entry).delete();
            if (pending != null) pending.cancel(false);
        }
    }

    /** Restore only previously opted-in debug subscriptions; never creates a grant. */
    public static void start(Context context) { start(context, true); if(!DigitalStudyIntegrationSession.releaseTestBuild())DigitalStudyExtendedLocalSync.start(context); }

    private static void start(Context context, boolean recover) {
        if (!DigitalStudyIntegrationSession.configured()) return;
        Context c = context.getApplicationContext();
        EVENTS.execute(() -> {
            if (entries(c).length == 0) return;
            try {
                if (!observing) {
                    StudySaathiDatabase.getInstance(c).getInvalidationTracker().addObserver(
                        new InvalidationTracker.Observer("student_profiles", "lesson_progress") {
                            @Override public void onInvalidated(@NonNull Set<String> tables) { changed(c); }
                        });
                    observing = true;
                }
                if (recover) changed(c);
            } catch (RuntimeException ignored) {
                // Periodic fallback remains scheduled. No existing app initialization is blocked.
            }
        });
    }

    private static File[] entries(Context c) {
        File[] files = directory(c).listFiles((dir, name) -> name.matches("digital-study-[a-f0-9]{64}"));
        return files == null ? new File[0] : files;
    }

    /** Raw SQLite deletes may not dispatch Room invalidation immediately. */
    public static void sourceDeletionCommitted(Context c) {
        if (DigitalStudyIntegrationSession.configured()) {
            try { changed(c.getApplicationContext()); } catch (RuntimeException ignored) { /* Periodic recovery. */ }
        }
    }

    private static void changed(Context c) {
        synchronized (LOCK) {
            if (pending != null && !pending.isDone()) return;
            pending = EVENTS.schedule(() -> {
                synchronized (LOCK) { pending = null; }
                refresh(c);
            }, DEBOUNCE_MS, TimeUnit.MILLISECONDS);
        }
    }

    private static Data read(File entry) throws Exception {
        JSONObject json = readJson(entry);
        String project = json.getString("project"), owner = json.getString("owner"), link = json.getString("link");
        String host = json.getString("default_uid");
        long profile = json.getLong("profile"), created = json.getLong("created");
        if (profile <= 0 || created <= 0 || !DigitalStudyPairingRepository.validId(link)
                || !entry.getName().equals(DigitalStudySyncWorker.key(project, owner, link)))
            throw new IllegalArgumentException("Invalid event subscription");
        return new Data.Builder().putString("project", project).putString("owner", owner)
                .putString("default_uid", host).putString("link", link)
                .putLong("profile", profile).putLong("created", created).build();
    }

    private static boolean matches(Context c, Data data) {
        FirebaseUser host = FirebaseAuth.getInstance().getCurrentUser();
        if (host == null || !host.getUid().equals(data.getString("default_uid"))) return false;
        FirebaseApp app = DigitalStudyIntegrationSession.open(c);
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        FirebaseUser owner = auth.getCurrentUser();
        return app.getOptions().getProjectId().equals(data.getString("project"))
                && DigitalStudyIntegrationSession.verified(auth) && owner != null
                && owner.getUid().equals(data.getString("owner"));
    }

    static boolean waiting(WorkInfo.State state) {
        return state == WorkInfo.State.ENQUEUED || state == WorkInfo.State.BLOCKED;
    }

    private static void enqueueCapture(Context c, File entry, Data data, WorkManager manager, String key) throws Exception {
        String unique = key + "-capture";
        for (WorkInfo job : manager.getWorkInfosForUniqueWork(unique).get(5, TimeUnit.SECONDS))
            if (waiting(job.getState())) return;
        synchronized (LOCK) {
            if (!entry.exists() || !read(entry).equals(data) || !matches(c, data)) return;
            manager.enqueueUniqueWork(unique, ExistingWorkPolicy.APPEND_OR_REPLACE,
                    new OneTimeWorkRequest.Builder(DigitalStudyCaptureWorker.class).setInputData(data)
                            .addTag(key).addTag("digital-study-integration").build());
        }
    }

    private static void refresh(Context c) {
        for (File entry : entries(c)) {
            try {
                Data data;
                synchronized (LOCK) { data = read(entry); }
                if (!matches(c, data)) continue;
                String key = entry.getName(), unique = key + "-event";
                WorkManager manager = WorkManager.getInstance(c);
                try { enqueueCapture(c, entry, data, manager, key); }
                catch (InterruptedException e) { throw e; }
                catch (Exception ignored) { /* Network wakeup must still be scheduled. */ }
                List<WorkInfo> jobs = manager.getWorkInfosForUniqueWork(unique).get(5, TimeUnit.SECONDS);
                boolean queued = false;
                for (WorkInfo job : jobs) {
                    if (waiting(job.getState())) {
                        queued = true; break;
                    }
                }
                if (queued) continue; // Existing queued work reads the latest committed Room rows.
                synchronized (LOCK) {
                    // Pause/disconnect may have removed the subscription while querying WorkManager.
                    if (!entry.exists() || !read(entry).equals(data) || !matches(c, data)) continue;
                    OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(DigitalStudySyncWorker.class)
                            .setInputData(data)
                            .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                            .addTag(key).addTag("digital-study-integration").build();
                    // Append at most one successor to an in-flight run, rather than cancelling a transaction.
                    manager.enqueueUniqueWork(unique, ExistingWorkPolicy.APPEND_OR_REPLACE, request);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); return;
            } catch (Exception ignored) {
                // No records are discarded. The existing periodic reconciliation remains the fallback.
            }
        }
    }
}
