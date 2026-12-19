# Phase 5.7 — practice quiz provenance and bounded history (candidate)

The existing PracticeActivity obtains an optional origin from the active student
ID and creation time at the start of a quiz and the configured debug integration's
current default Firebase host UID (hashed locally). The async start callback is
guarded by the attempt sequence and current account. At completion the existing
local quiz save still works even when provenance is unavailable. The repository
records provenance only for a newly inserted attempt, in the same Room source
transaction, and only when the original host still matches and the inserted
attempt belongs to the exact active student identity. No UI, export consent,
production config or existing authentication was changed.

A private, lazily created SQLite metadata table binds the attempt row to an
opaque UUID, host digest, student ID and creation time. No Room schema version
change. INSERT/UPDATE/DELETE triggers on quiz rows and student identity changes
invalidate old provenance (including INSERT OR REPLACE without recursive delete
triggers). Ordinary student edits/active-status changes do not remove history.
The metadata is outside the existing logical backup/cloud table allowlists.
Physical copies, in-flight restores or unusual account/session transitions
still need end-to-end verification; optional origin is not proof of exclusive
ownership or a substitute for a verified grant.

The candidate page scanner selects only bound rows for the exact student and
host, requires quiz_results scope, returns a bounded local keyset cursor (1–100
records) and emits only the existing digital allowlist. It validates answer
counts, percentage and timestamps, rejects private file references and checks
the existing text/chunk format. It never exposes local primary keys as payload
fields. Retry uses the stable per-attempt UUID. Scanner is not connected to
the active capture, Outbox, WorkManager, Firebase or Family Hub.

Existing legacy/imported attempts without trustworthy provenance remain intact,
but are not exported or attributed using timestamps alone. Historical records
with valid new provenance can be scanned in pages. A future explicit
legacy-reconciliation workflow would need verifiable source ownership, previews
and owner approval before adding any local reassignment behavior; absent such
proof, legacy rows remain local. No automatic adoption. Existing explicit
profile deletion still deletes its local quiz rows as before; remote result
tombstones and cross-device identity/recovery handling remain pending.

Validation: local javac compile of candidate classes against actual installed
Android/SQLite/Firebase APIs (temporary generated BuildConfig stand-in);
synthetic SQLite checks using the exact Java-emitted DDL, trigger and page
query SQL for legacy exclusion, scope identity, pagination cursor, replacement
invalidation and preservation of source records. Android instrumentation cases
added for rollback, account switch, pagination/replay, legacy exclusion,
same-ID restore, cancellation, field allowlist and invalid scores. Device
execution and live Firebase tests still require separate verification.
