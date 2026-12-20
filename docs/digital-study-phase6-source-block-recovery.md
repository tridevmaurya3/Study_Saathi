# Phase 6.3G — Extended conflict and source-block recovery (partial)

The extended publication transaction now permits identical-state retry only
at the expected/base revision or its immediate successor, not an arbitrary
later identical-hash revision. Missing/malformed existing revision and unknown
deletion state fail closed. The existing pilot transaction is unchanged.
This is not a general reconciliation algorithm.

A summary blocked by the local source preflight before any recorded send
failure is marked privately in the existing outbox schema (blocked=1,
failures=0, retry_at=-1). During a later current, receipt-fenced approved
summary scan, only the exact project/owner/link/student/record/parent,
immutable payload and FIFO head can become eligible again. No record is
deleted, no revision is adopted, and network failures or prior conflicts are
not cleared. A changed or withdrawn payload remains blocked; a complete
remote withdrawal and tombstone protocol is still required.

Smart Exam provenance and approved consent dialog were inspected. That
dialog explicitly disables Smart Exam and only allows verified practice quiz
history. A prior quiz receipt is not permission to stage Smart Exam. Separate
informed consent and UI preview/approval, plus save notification and exact
queued source verification, remain required. Existing exam history is intact.
Both extended publication and receiver activation remain disabled; no new
Firebase rules, paid services, or production configuration were changed.

Verification: five JVM tests for the revision classifier and eleven executed
SQLite cases for the exact recovery WHERE predicate (including wrong
identity, payload, mapping, prior failure, non-summary and FIFO predecessor).
Android instrumentation test added, not run locally. Actual Firebase, release,
and two-device acceptance remain open. No UI changes in this phase.
