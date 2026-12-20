# Phase 6.3E — source approval gate and closed dashboard wiring

The current debug profile/progress pilot remains active as before. Extended
publication is not enabled. No new field, permission, Firestore rule/config,
database migration, file transfer or paid plan is introduced.

Study Saathi's generated lesson summary capture now requires the same local
review and parent approval/readable-content criteria as its Child Mode entity.
The existing parent_approved column is read only in a SQL predicate, never
exported. Draft and unapproved local content are preserved and not staged by
new summary capture. Chapter headers and original structured digital pages
retain the prior scope and exact-student rules. Already-staged rows are not
deleted or acknowledged; the candidate currentApprovedSummary preflight
compares current approved source projection, exact stable IDs and parent to
the queued payload. This is not yet called by an online extended worker.
Approval loss after publication and race-safe server revocation need an
explicit tested protocol; absence from a capture is not a deletion tombstone.

Validation: source Java compilation using actual cached Android/SQLite/Firebase
APIs and source dependencies; emitted Java CONTENT_SQL checked on synthetic
SQLite fixture (6 assertions: approval, cross-student, wrong identity,
revocation, reapproval, row retention). Updated instrumentation fixtures
cover approval gate and queued preflight; not run on Android.
