# Phase 6.3H — Explicit chapter summary withdrawal (partial)

Chapter summary draft update, resubmission, rejection, processing and failure
now record device-local host/student/chapter/content identity evidence in the
same Room transaction before leaving a currently approved readable state.
A failed mutation rolls back evidence. Explicit reapproval retires the exact
evidence transactionally. The staging scan also clears evidence for a currently
approved exact source and ignores missing, reused or other-account rows.
The journal is additive (no Room schema version migration) and has no content
or file payload. Its table is outside the existing backup table allowlist.

Receipt-fenced staging now queues a summary tombstone only for an existing
canonical source mapping and an exact live acknowledgement from the same
project/owner/link/student/record/parent. An unknown record, existing
tombstone, or different grant is not adopted. Any pending FIFO operation
defers withdrawal; no pending record is dropped or its revision fabricated.
A valid queued historical withdrawal may finish before a reapproved successor
is delivered. This does not remove original local content, pages or chapter
metadata. Broader scope revocation, pending/blocked predecessor reconciliation,
direct individual summary deletion evidence, and remotely tested withdrawal
remain pending. No publication/receiver acceptance gate was opened.

Validation: Java compilation with cached Android/Room/Firebase API jars and
a typed stand-in for the generated application Room database; 21 executed
SQLite checks using compiled SQL constants (rollback, identity, restored/
reused row, reapproval, exact live receipt and grant). Four instrumentation
cases added but not run locally. Smart Exam remains separately disabled by
the existing approved consent UI; no new UI/configuration/permission, Firebase
production rules, paid service, branch or destructive migration.
