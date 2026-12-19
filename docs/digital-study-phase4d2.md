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


## Reliability follow-up: network-independent staging

Once an active server grant, exact local student and recipient access pointer have
been revalidated by the network worker, its explicit profile/progress scope is
cached in the existing private no-backup subscription. This is only permission
to stage local digital snapshots, not to send data. A separate unconstrained
WorkManager capture job executes on Room events and restart recovery, including
when offline. Every upload still requires current online grant and pointer checks.
An old subscription without cached proof must first complete online verification.

Local and online captures serialize, and each local snapshot checks the same consent
before enqueue; pause/sign-out removes consent, and confirmed revocation cancels
capture before purging pending copies. Repeated events use a bounded 1.5-second
coalescing window instead of indefinitely postponing work during continuous edits.
A future retry remains pending and other due records may drain. Canonical records
already queued under a different grant are deferred rather than reassigned or
blocking unrelated records; the periodic reconciliation retries after prior entries
clear. No automatic revision adoption or conflict override is introduced.

No Room/outbox schema change, release enablement, Firebase rule change, new UI,
source deletion propagation or full edit-history guarantee. Short intermediate
edits inside a coalescing window, process termination before capture, and raw SQLite
writes may still only reconcile the latest committed state. Actual device coverage
is pending; added JVM scope and Android SQLite tests cover the staging policy,
FIFO persistence, retry-head and grant-isolation edge cases.
