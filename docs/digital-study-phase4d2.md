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

## Explicit source deletion reconciliation (debug-only candidate)

Only the existing user-authorized permanently-delete-profile repository path
records deletion evidence. The auxiliary SQLite journal is created lazily in the
same source transaction and records the host-account digest, profile ID and
creation time plus the profile/progress source keys. It is not in the existing
backup table allowlist; no Room entity version or existing table is altered.
No journal is written in release or when the isolated integration is disabled.

Missing source rows alone do not authorize a remote deletion (restore, identity
mismatch, partial reads are not proof). For a matching explicit deletion, the
capture path only uses existing opaque record IDs and the exact approved
profile/progress scopes. A tombstone enters the same immutable outbox with a
known acknowledged revision or a pending predecessor; it does not adopt an
unknown server revision or transfer another grant's pending operations.
After acknowledgement the same tombstone is deduplicated by its empty payload
hash. The online publisher revalidates the current grant and recipient pointer
inside the atomic transaction, as before. The receiving reader already treats
tombstones as empty records. No Firebase rules changed.

An existing profile restored with the same creation identity suppresses and retires
its old journal evidence when observed; a different profile reusing a numeric ID
does not. Previous queued writes can precede a tombstone; revision conflicts
remain blocked for explicit later resolution. An old deletion that predates the
journal, raw SQLite/backup deletion, missing prior record mappings, and independent
chapter/progress deletions outside the explicit profile repository path are not
inferred. Existing grants are not automatically revoked. The receiver's 25-record
limit (including tombstones) still requires separate pagination work.

Added isolated Android SQLite journal and outbox tests, including rollback,
restored identity, host isolation, unknown records, FIFO and deduplication.
Actual emulator/device execution and two-device testing remain required.
