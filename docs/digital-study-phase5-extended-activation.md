# Phase 5.9A — consent boundary and observation plan (partial)

The current "Start test sync" confirmation explicitly allows profile and
progress only. A grant can have additional scopes, but those are not local
consent for automatic publishing. The active worker now intersects the
current server grant with the pilot categories before capturing, and the
outbox runner selects due rows only for the exact verified student and
permitted pilot tables. Its retry query uses the same constraint. A staged
extended record or foreign student row cannot be accidentally sent by an old
pilot worker or trigger an endless pilot retry. It remains in the outbox;
nothing is silently discarded. Online per-record grant/pointer/revision checks
continue to run in the existing repository.

A candidate extended observation planner maps the intersection of fresh
confirmed and server-verified categories to specific Room tables. It requires
curriculum for digital_content and only includes quiz_attempts for quiz results;
Smart Exam summaries are not a Room table, and need their own safe source
notification and host provenance before activation. The planner does not
register an observer, alter WorkManager or grant access. Existing profile and
progress observation, restart recovery, periodic fallback and app UI remain
unchanged. No new categories are automatically uploaded.

Remaining before Phase 5.9 can be accepted:
- Owner-approved app-themed explicit category consent previews (not just
  pairing scope selection) and durable, versioned local consent proof tied to
  project/owner/host/link/student/recipient; pause/revoke/account fencing.
- Wire extended source observation, bounded local staging and online worker
  selection to that proof; verify partial scans and retry recovery.
- Smart Exam host/backup provenance and notification.
- Receiver pagination, structured-content parity previews/approval, cross-device
  deletion safety, dedicated debug device/emulator verification. No production
  configuration/rules changes before separate review and approval.

Validation: local Java compilation of changed outbox/runner/observation and
real dependencies against installed Android/Firebase/SQLite APIs (temporary
generated BuildConfig stand-in), exact emitted SQLite selection predicate
tested with synthetic cross-student, extended, profile/progress and retry
fixtures, scope-to-observer planner executed on JVM. New JVM and Android
instrumentation tests added; Android runtime and network tests are pending.
The full worker Android build is verified separately by CI.
