# Phase 6.3J — Smart Exam consent and automatic local staging (partial)

The approved themed dialog now offers a separate initially unchecked Smart
Exam results option, available only under the existing verified quiz_results
server grant. The option creates an explicit local smart_exam_results
selection, never a new Firestore scope, and never implies practice-quiz
capture. Historical quiz-only receipts do not opt into Smart Exam. The
existing pairing confirmation rechecks the server grant and recipient
pointer using the server scope vocabulary; the private receipt remains
generation-bound. No default account or existing study fields change.

Newly committed, provenance-verified Exam summaries notify the debounced
local WorkManager dispatcher after the store lock is released. Only
matching host/profile/creation identity and current receipt explicitly
selecting Smart Exam can enqueue this event. Bounded UUID history scans
stage allowlisted summaries in the existing deduplicated outbox under
the receipt fence. A private, generation-bound independent cursor persists
across restart, retries long histories, and is removed on revocation.
The 15-minute periodic local fallback remains. No new Room schema or
server rules. Android force-stop and deferred blocked records still require
runtime acceptance verification. Pending copies remain private on pause as
in the existing outbox design.

The extended network gate is false, and Smart Exam remains explicitly
excluded from the online selector and publication policy. No automatic
network delivery, Family Hub refresh, expanded server access, production
configuration or paid plan. Local UI and worker code are implemented;
full Android build and actual two-device/WorkManager instrumentation
remain pending. Nine JVM policy tests passed; three receipt/cursor
instrumentation cases added, not run locally.

## Phase 6 close-out baseline
The six remaining implementation work blocks at the start of 6.3J were:
1. 6.3J Smart Exam consent/local staging: code implemented; runtime acceptance pending.
2. 6.3K Smart Exam secure online drain/receiver: pending.
3. 6.3L blocked-predecessor and withdrawal reconciliation: pending.
4. 6.3M bounded large-content backfill, chunk reads and performance: pending.
5. 6.3N multi-student dashboard and structured OCR parity acceptance: pending.
6. 6.4 permitted reverse-integration review/implementation: pending; new write behavior requires approval.

These are a fixed planning baseline, not claims of six original roadmap
phases or a measured effort percentage. Each may require documented
subtasks; do not count any block complete until its acceptance checks
pass. Phase 6.1, 6.2 and 6.3 remain partial; Phase 6.4 remains pending.
Across 25 normalized main packages: one foundation complete, 19 partial,
five pending. Strict complete 4%; started or complete 80%.
