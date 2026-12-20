# Phase 6.3F — closed extended publication worker candidate

The existing isolated profile/progress pilot and local-only extended staging
remain unchanged in active behavior. DigitalStudyPublicationPolicy.enabled()
is deliberately false, checked by WorkManager scheduling, worker, runner and
repository. No extended network task will be enqueued or upload called.

- Separate exact project/owner/link/student selector shares existing FIFO,
  acknowledged-parent dependency, tombstone ordering, blocked and retry
  semantics. Eligible tables are curriculum/subjects/books, chapters/content/
  pages (requires curriculum AND digital_content), and bound quiz attempts.
  Pilot tables and legacy/unbound Smart Exam rows are excluded. No DB schema
  changes or record/queue purge. Consent scope intersection has one shared
  implementation used by staging, receipts, selector and publication.
- Candidate network worker is connected to approved receipt scheduling and
  completed local staging hooks, with network constraint, unique event request,
  15-minute periodic fallback, max eight drain operations per run. Checks
  exact host and named integration account, existing student mapping, current
  consent receipt generation, server-confirmed grant and recipient pointer.
  Each transaction rechecks recipient, pairing, scopes, pointer and ancestry;
  local consent and current source student are rechecked before writes.
  Summary upserts also use the source parent-approved exact payload preflight.
- Current local consent/approval cannot atomically fence an in-flight remote
  Firestore commit. An acknowledged committed revision is retained even if
  local consent changes while awaiting it. Remote grant revocation is fenced
  by transaction reads, but actual concurrency/revocation tests are required.
  A stale summary head is blocked without deleting original or successor.
  Automatic resolution of those heads, remote tombstone/withdrawal for
  previously published summaries, cross-device approval and generation
  protocol, and Smart Exam receipt-bound worker capture remain pending.
  Do not open the gate until these acceptance requirements and Firebase
  rule/index/device tests are satisfied. No permission or production Firebase
  configuration changes.
- Previous Phase 6.3E Study Saathi Android build/unit-test CI and Family Hub
  Android Build CI both succeeded. Local five JVM policy tests and eight
  synthetic SQLite assertions against emitted Java selector passed. Local
  compilation of policy, outbox, transport, receipt and runner against
  actual APIs and source dependencies passed. Worker/local hooks were checked
  against cached Android/Firebase/WorkManager APIs with type-only stand-ins
  for generated BuildConfig and app DB/scheduling dependencies, not a full
  Android build. Added Android outbox instrumentation test, not run on device.
  No real network upload, emulator or two-device test performed.
