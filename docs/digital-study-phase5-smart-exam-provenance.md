# Phase 5.9D / 6.1A — Smart Exam provenance and receiver pagination foundation

New Smart Exam sessions optionally capture the current configured debug host
account digest at generation. A submitted result continues to save to its
existing local history. For a newly inserted result only, when the original
host digest still matches, a separate no-backup AtomicFile sidecar records
the hashed attempt key, host digest and SHA-256 of the exact persisted summary.
This contains no answers, original scan references or new educational payload.
Receipt write failure or a crash between the summary and receipt safely leaves
a local-only result. Existing result keys are never automatically adopted,
even if an old session is saved again. Restored/copied rows without local
evidence or with modified raw summaries fail closed. A restored identical
original payload with its existing valid device provenance is still the
same original attempt; broader physical backup or account/session continuity
requires real device validation.

The owned-history API pages only exact profile ID, creation identity, host
digest and matching summary evidence by stable attempt UUID. The candidate
projection checks exact current Room student identity, the quiz_results grant
scope, approved summary fields, totals and Unicode/chunks. The old unproven
Smart Exam projection entry point is replaced by the provenance-bound page API.
The existing UI's verified quiz consent explicitly excludes Smart Exam; no
Smart Exam sharing, worker hook or new permission is activated by this change.
Smart Exam source notification, updated consent preview/approval, receiver
rendering and actual tests remain required before staging.

Family Hub's existing receiver uses a single 25-manifest limit. A new
candidate server-only keyset pager uses explicit document-ID order, pages of
25 with one lookahead, retains the cursor across tombstones, preserves
manifest identity/revision, and uses the existing SHA-256 verified reader for
each active payload. It fences stale callbacks and does not persist data.
Current grant/pointer revalidation before and after each page, live refresh
across page boundaries, themed pagination preview and integration with the
existing viewer remain required. The visible 25-record pilot remains unchanged.
No UI, production Firebase rules, table schema or backup changes.

Validation: Android instrumentation tests added for new result host/student
isolation, exact cursor replay, legacy exclusion, account switch, changed
payload and missing provenance. Local Java compilation against cached
Android/Firebase/SQLite API jars passed for the candidate Smart Exam code
(temporary generated BuildConfig stand-in) and the Family Hub pager with
the actual current reader, export policy and chunk helpers. Firebase queries,
device instrumentation and UI runtime were not executed.
