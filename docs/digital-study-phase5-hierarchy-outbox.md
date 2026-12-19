# Phase 5.3 — parent-aware outbox receipts (candidate foundation)

The private, no-backup Outbox database upgrades from v1/v2 to v3 without
dropping its queue or receipts. Acknowledgements now retain immutable table
and parent IDs alongside the canonical revision and hash. New curriculum
subjects/books and chapter/content/page entries require a non-empty parent;
root categories require an empty parent. Self-parenting is rejected.

Both snapshot capture and tombstone capture validate the acknowledged
mapping before deduplicating, so identical payloads cannot mask a parent
or table conflict. A hierarchical tombstone retains its original opaque
parent ID; unknown records cannot be tombstoned, pending predecessor
revisions are inherited, and duplicate tombstones remain deduplicated.
Direct enqueues against a known receipt cannot silently replace its revision.

Legacy v2 receipts do not prove a parent or table. Compatibility is limited
to the original active root-only profile/progress pilot (whose record IDs
are generated per table); a legacy receipt cannot authorize a hierarchical
operation. The next acknowledged root operation stores the complete mapping.
Migration does not alter Room or original educational records. An older APK
opening a v3 Outbox is not supported/tested; the Android helper's default
version downgrade rejection remains in place rather than discarding the queue.

This is **not** activation of curriculum or content delivery. No consent,
worker scopes, deployed rules, Firebase config, or UI were changed.
Before activation, add verified parent existence/type and grant dependency
checks, parent-before-child publication and child-before-parent deletion
scheduling (including blocked/failed dependencies), safely mapped deletion
journal reconciliation after restore, and receiver pagination/rendering.
A parent ID here is identity metadata, not proof of a live remote parent.

Tests: added Android instrumentation cases for parent-aware tombstones and
revision inheritance after reopen, mapping conflicts even with identical
payload, required parent shape, and v1/v2 migration preserving pending
records, retries and old receipts. Synthetic local SQLite checks validate
the actual DDL and non-destructive migration; real Android execution still
requires an emulator or device.
