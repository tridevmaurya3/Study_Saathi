# Phase 5.2 — curriculum deletion evidence (debug candidate)

The existing explicit book, subject, curriculum and student permanent-deletion
repository paths now record curriculum identity evidence inside the same Room
transaction before deletion and cascade. Failed deletes roll back the marker.
This is gated by the existing separate debug integration configuration and
current primary Firebase host identity. No release activation, changes to
authentication, production Firebase configuration or UI are included.

The separate local journal stores a hashed host key, exact student ID and creation
time, record type and local row/creation identifiers, plus parent identifiers.
There are no educational payloads, file references or binary originals.
Its table is not part of the existing logical backup table allowlist; no Room
entity/schema version or destructive migration is added. Legacy zero creation
timestamps are deliberately skipped (unverified identity). Hiding subjects and
unobserved missing rows do not create evidence.

The candidate reconciler returns only explicitly marked, still-absent records for
the exact host/student and curriculum scope. Book records precede subjects and
curriculum, and their parent keys match the projection candidate. An observed
restored exact identity retires the marker; a reused numeric ID with a different
creation time is not treated as that identity.

**Not yet activated:** the reconciler is not connected to the scheduler, outbox
or receiver. A fresh, explicitly approved curriculum-sharing consent flow, opaque
record/parent mapping, authenticated grant checks and parent-aware outbox receipts
and tombstone delivery are still required. Before enabling delivery, integrate
successful backup/restore and identity-replacement paths with reconciliation so
an intermediate restore followed by another absence cannot be mistaken for an old
deletion. Until then there is deliberately no cloud curriculum deletion. Chapter,
page and quiz deletion coverage is a later step. This does not alter the active
profile/progress pilot.

Validation: added isolated Android instrumentation cases covering single and
cascade delete, sibling/account/student isolation, permission denial, rollback,
missing-row-only rejection and restored/reused identities. Runtime instrumentation
requires a device/emulator. Exact SQL was also checked using synthetic SQLite
fixtures; this is not Android runtime verification.
