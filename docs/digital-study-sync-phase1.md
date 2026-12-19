# Digital study integration — phase 1

This is a compatibility and privacy foundation, not an operational cross-app link.
Existing Study Saathi workspace and backup routes remain independent. The JSON contract
is an explicit field allowlist. The Java projector does not perform network operations.
Only after a verified per-student grant may a transport use its output. Future integration
must validate field and type on the receiving side, derive identity from authenticated
membership rather than an email or a local numeric ID, and prevent cross-family reads.
No live Firebase rules are changed. Shared notes and other future categories require their
own approved mappings and tests. The transport must handle large UTF-8 text without
truncation and use stable IDs, revisions, tombstones and idempotent retry.

Legacy Family Workspace changes:
- Do not serialize Cursor BLOB values for outbound record sync.
- Preserve newer queued edits when an earlier remote write completes.
- Make queued change revisions monotonic even for edits in the same second.
- Cancel the old periodic flush when switching sessions; ignore stale callbacks.
- Existing local data and backup files are not cleared or migrated.
- Known outstanding issues: family-scoped outbox identity, old chunk retention races,
  server-side role restrictions and live end-to-end test. Do not reuse this legacy
  workspace collection as a cross-app authorization boundary.

Contract path: docs/digital-study-sync-v1.json.
