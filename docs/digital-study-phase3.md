# Digital content Phase 3 — candidate transport

The isolated candidate adds a single canonical record collection per owner/student.
Approved link scopes remain server-authoritative. The owner creates a reader pointer
only after a link is approved; every recipient read resolves the current link, so
revocation stops future server access. Only the source owner publishes. Recipient
edits/assignments require a separate command and outbox protocol in a subsequent phase.

The repository projects known text/scalar fields, splits valid Unicode into bounded UTF-8
chunks, publishes manifest and chunks atomically, and checks SHA-256 and current revision
on reads. Concurrent changes require the exact previous revision; identical content returns
without extra writes. Tombstones prevent stale offline updates. Old versions may be pruned
after a successful publish and cannot be read by recipients. The receiver treats a missing,
corrupt or changed manifest as a retry/error, never partly displays it. Server rules enforce
ownership, scopes, revisions, sizes and version access; the client validates content integrity
and schema. The source is trusted to project its own content; do not claim the rules alone
can inspect arbitrary serialized OCR text for embedded assets.

A private device mapping persists opaque IDs, not raw local IDs in cloud paths. It is scoped
to account and student creation timestamp. Cross-device adoption/dedup of legacy local
rows must be explicitly reconciled before enabling multi-source publishing.

Smart Exam now stores submitted result summaries locally under the original profile identity
and stable attempt ID, including provisional written-answer counts. No full answers or scan
assets are included. Existing quiz tables/notes/backups remain unchanged. The result store
can enumerate records for Phase 3 publishing, but automatic outbox integration and UI
are still pending. Old exams that were never persisted cannot be reconstructed.

No production Firebase rules or configuration changed. No new auto-sync starts. Use the
demo emulator workflow for all access and transaction tests. The next phase must wire
student selection, explicit grant consent, persistent outbox, retry scheduling, cache
purge on revoke, Family Hub Android/Web integration and real device tests. Configure a
shared authenticated Firebase app with memory-only sensitive caches before activating.
