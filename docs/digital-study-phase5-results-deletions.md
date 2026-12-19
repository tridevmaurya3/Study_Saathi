# Phase 5.6 — result capture and explicit chapter deletion evidence (partial)

Smart Exam summaries are persisted separately from Room. The existing store binds
the attempt to the student ID and creation timestamp captured at exam generation.
The candidate requires an exact current student identity, the quiz_results scope,
a matching persisted attempt key and UUID, and validates the integer counts,
marks, percentage and elapsed time before projecting the existing allowlist.
Written answers, answer explanations, source evidence, binary data and unknown
fields are not included. The existing store is not reset or migrated. This is
a read-only projection, not an independent authorization decision, worker hook,
or cross-account ownership attestation. Host-account/backup ownership and
provenance must be verified before enabling it.

Legacy Room quiz attempts only store profile_id (not student creation identity).
They cannot safely establish ownership merely by comparing timestamps after a
restore or ID reuse. No quiz export is enabled by this change; a durable
identity binding for new attempts and an explicit safe legacy reconciliation
strategy are still required. The existing quiz records remain untouched.

Chapter and page deletion evidence is written before confirmed direct deletion,
and before explicit student/curriculum/subject/book cascades, in the same source
transaction. The local journal stores only host digest, student identity, source
row identity and immediate parent identity. Candidate scanning requires both
curriculum and digital_content scopes; it excludes other accounts/students,
retains markers for reused IDs with different creation times, and retires markers
when an exact record is restored. No absence-only tombstones or remote writes
are generated. Replacement paths and the unused generic content-delete method
are intentionally not instrumented; explicit replacement/deletion semantics,
backup reconciliation and cross-device conflicts require further verification.
The journal is configured only for the existing isolated debug integration.

The new candidate methods are not wired to active capture/outbox/WorkManager.
No Firebase rules, permissions, release configuration, UI, original-file
transfer, or existing backups were changed. Family Hub rendering must meet
the cross-app presentation parity gate in AGENTS.md before content activation.

Validation: new Android instrumentation cases for result field allowlisting,
invalid counts, private references, exact restore, rollback, cascade and
student/scope/account isolation. Local javac compilation against installed
Android/Firebase/SQLite APIs (temporary generated BuildConfig stand-in) passed.
Synthetic SQLite execution of the actual restore predicate passed exact
identity, removed page, reused chapter ID and student isolation checks.
Device execution, Android builds and live delivery need separate verification.
