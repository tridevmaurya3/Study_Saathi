package com.tridev.studysaathi.family;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/** Durable local staging, independent of network availability. Never publishes anything. */
public final class DigitalStudyCaptureWorker extends Worker {
    public DigitalStudyCaptureWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }
    @NonNull @Override public Result doWork() {
        if (isStopped() || !DigitalStudyIntegrationSession.configured()) return Result.success();
        try {
            DigitalStudyChangeSync.captureLocal(getApplicationContext(), getInputData(), this::isStopped);
            return Result.success();
        } catch (IllegalArgumentException | IllegalStateException e) {
            // Invalid consent, invalid projection or identity mismatch must not be auto-adopted.
            return Result.failure();
        } catch (Exception e) {
            return Result.retry();
        }
    }
}
