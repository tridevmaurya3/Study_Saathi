# Phase 5 — curriculum source projection (candidate, not enabled)

Study Saathi now has an isolated curriculum extraction candidate for school curriculum,
subjects and books. Each query joins to the exact local student ID and creation timestamp,
selects only contract fields plus internal identity keys, and applies DigitalStudyExportPolicy.
A consistent SQLite snapshot preserves parent/child relationships. Subject and book keys
combine their row identity and creation time; keys must subsequently be mapped to opaque
record IDs via DigitalStudyIdentityStore. Legacy zero timestamps fail closed pending a
safe identity adoption strategy. No inference of deletion, no mutation of existing records,
and no Room schema migration.

The candidate is intentionally not wired to the scheduler or outbox. Existing Start test sync
explicitly describes profile/progress only. An approved app-themed consent update and fresh
explicit curriculum opt-in are required before wiring, along with hierarchy-aware tombstones
for explicit subject/book/curriculum deletion, offline/online capture, parent manifest
handling, and receiver pagination/authorized rendering. Existing debug and release behavior,
Firebase configurations, and deployed security rules remain unchanged.

Added isolated Android instrumentation test coverage for exact student identity, scope
denial, hierarchy, stable keys after updates, Hindi text, excluded private fields,
cancellation, and forbidden file-reference content. Actual runtime execution requires
an Android emulator/device; building the instrumentation APK does not execute the test.
