package com.tridev.studysaathi.data.ai;

import android.os.Handler;
import android.os.Looper;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.tridev.studysaathi.BuildConfig;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/** Authenticated transport for the optional Floating AI text backend. */
public final class CloudflareStudyTutor {
    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private CloudflareStudyTutor() {}

    static boolean isConfigured() {
        return !BuildConfig.CLOUDFLARE_STUDY_WORKER_URL.isEmpty();
    }

    static void ask(String prompt, FirebaseStudyTutorClient.TutorResultCallback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            MAIN.post(() -> callback.onError(errorForStatus(401)));
            return;
        }
        AtomicBoolean complete = new AtomicBoolean();
        Runnable timeout = () -> {
            if (complete.compareAndSet(false, true)) {
                callback.onError(new RequestException(408,"जवाब आने में समय लग रहा है। फिर कोशिश करें।"));
            }
        };
        MAIN.postDelayed(timeout, 50_000);
        user.getIdToken(false).addOnCompleteListener(task -> {
            String token = task.isSuccessful() && task.getResult() != null
                    ? task.getResult().getToken() : null;
            if (token == null || token.isEmpty()) {
                finish(complete, timeout, callback, null, errorForStatus(401));
                return;
            }
            NETWORK.execute(() -> {
                if (complete.get()) return;
                try {
                    finish(complete, timeout, callback, send(prompt, token), null);
                } catch (RequestException error) {
                    finish(complete, timeout, callback, null, error);
                } catch (Exception error) {
                    finish(complete, timeout, callback, null, errorForStatus(503));
                }
            });
        });
    }

    private static SmartTutorAnswerResult send(String prompt, String token) throws Exception {
        HttpURLConnection connection = (HttpURLConnection)
                new URL(BuildConfig.CLOUDFLARE_STUDY_WORKER_URL).openConnection();
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(35_000);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] body = new JSONObject().put("prompt", prompt).toString().getBytes(StandardCharsets.UTF_8);
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
            }
            int status = connection.getResponseCode();
            if (status != 200) throw errorForStatus(status);

            StringBuilder data = new StringBuilder();
            try (BufferedReader input = new BufferedReader(
                    new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                char[] buffer = new char[2048];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (data.length() + count > 32000) throw new IOException("Response too large");
                    data.append(buffer, 0, count);
                }
            }
            JSONObject response = new JSONObject(data.toString());
            String answer = response.optString("answer").trim();
            if (answer.isEmpty()) throw errorForStatus(502);
            return SmartTutorAnswerResult.fromCloudflare(answer, response.optString("model"));
        } finally {
            connection.disconnect();
        }
    }

    private static void finish(AtomicBoolean complete, Runnable timeout,
                               FirebaseStudyTutorClient.TutorResultCallback callback,
                               SmartTutorAnswerResult answer, RequestException failure) {
        MAIN.post(() -> {
            if (!complete.compareAndSet(false, true)) return;
            MAIN.removeCallbacks(timeout);
            if (failure == null) callback.onSuccess(answer);
            else callback.onError(failure);
        });
    }

    static RequestException errorForStatus(int status) {
        switch (status) {
            case 400: return new RequestException(status,"सवाल या उसका संदर्भ बहुत लंबा है। छोटा करके भेजें।");
            case 401:
            case 403: return new RequestException(status,"Study Saathi खाते में फिर साइन इन करके सवाल भेजें।");
            case 429: return new RequestException(status,"Cloudflare AI की उपयोग सीमा पूरी हो गई है। कुछ देर बाद दोबारा कोशिश करें।");
            case 502: return new RequestException(status,"AI से खाली जवाब मिला। सवाल दोबारा भेजें।");
            default: return new RequestException(status,"Cloudflare AI अभी उपलब्ध नहीं है। कुछ देर बाद फिर कोशिश करें।");
        }
    }

    public static final class RequestException extends IOException {
        private final int status;
        private RequestException(int status, String message) { super(message); this.status=status; }
        boolean isTransient() { return status==408 || status==502 || status==503 || status==504; }
    }
}
