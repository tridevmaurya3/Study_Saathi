# Phase 4D2 — event-driven debug pilot (incremental candidate)

The existing Phase 4D1 verified, isolated debug pilot remains the authorization boundary.
No release integration, new UI, schema migration, file transfer, production rules or
reverse writes are included. Only student profile and learning progress remain active.

After explicit Start test sync, the new event subscription is stored atomically in
the private no-backup directory (only the same work identity metadata, not passwords
or payload). Room observes the two relevant tables, debounces invalidations for 1.5
seconds, and schedules network-constrained WorkManager jobs. Waiting work coalesces
additional events and a running event may receive one successor. The worker reuses
all existing account, grant, student, scope and receipt validation. A full drain that
still has due records now retries instead of waiting for the next periodic window.
Pause, sign-out and confirmed revocation remove subscriptions and cancel tagged work;
in-flight transactions may finish as before. At app startup, persisted subscriptions
resume the observer and schedule reconciliation for matching accounts.

The 15-minute periodic fallback remains important: raw SQLite writes outside Room
(such as restore/legacy import), process death, delayed Android jobs and force-stop
can prevent immediate notifications. Offline latest state remains in Room until
network-constrained capture runs; intermediate offline snapshots and source deletion
tombstones are not yet guaranteed. Old Phase 4D1 schedules retain periodic behavior;
press the existing Start test sync once to activate the new event subscription.
Room invalidation is table-level, so multiple active grants can be rechecked; receipts
prevent unchanged record writes but this is not yet full incremental per-record capture.
No claim of device-level instant delivery is made.

Validation: JVM test checks waiting/running/terminal event policy; actual instrumented
Room, restart, offline, multiple-grant and two-device tests must be performed with the
dedicated synthetic test project before this phase is considered complete.
