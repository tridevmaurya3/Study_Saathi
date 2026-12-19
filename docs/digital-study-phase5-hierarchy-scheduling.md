# Phase 5.4 — hierarchy-aware scheduling (candidate)

The existing v3 outbox now selects eligible record heads rather than simply
selecting the first due head. No database schema change is required.

* A child upsert must have a live acknowledged canonical parent with the
  expected table under the same project, owner and student; it cannot bypass
  an earlier or blocked pending parent operation (even on a different grant).
* A parent tombstone waits while a directly related acknowledged child is live
  or an earlier child operation remains queued. A child tombstone can proceed
  without a live parent so cleanup can recover. A root operation on a different
  record remains eligible.
* The retry check uses the same dependency predicate, ignoring only the due
  time. A missing/blocked dependency without runnable work does not spin the
  immediate retry loop. Delayed but eligible parent work is still retryable.
* The canonical write transaction validates the typed ancestor chain and live
  revision for child upserts under the same owner/student. Queued child upserts
  additionally require each ancestor's existing grant scope. No additional
  scope is granted and no new permissions are activated. Tombstones retain their
  own scope check even if the parent has already disappeared.

This is a conservative scheduler: contradictory FIFO histories (e.g. a live child
updated only after an earlier parent tombstone) may wait for explicit resolution;
no pending data is discarded. Waiting dependency operations are still counted
as pending, not as permanently blocked. The local receipt/queue checks cover
known children on this device, not all possible remote children from other
devices. Before enabling hierarchical sharing, implement and validate the
server-side cross-device deletion invariant, blocked dependency status and
resolution, restore-aware reconciliation, approved scope activation, and real
Firebase/emulator tests. The current profile/progress pilot remains root-only;
no curriculum/chapter/quiz worker capture, release activation, Firebase rules,
app UI, or new permissions are changed here.

Validation: added Android instrumentation tests for parent-first acknowledgment,
blocked parents and independent records, wrong parent type, child-first
tombstones, retry windows, and preserved existing child receipt tests with
valid parent fixtures. The actual Java queue eligibility expressions were
compiled against the Android SDK and extracted, then executed using synthetic
SQLite fixtures for ordering, isolation, missing/wrong/deleted parents,
retry windows, and cross-grant pending dependencies. This is not Android
runtime execution and does not test actual Firestore transactions.
