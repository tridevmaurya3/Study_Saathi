# Phase 5.8 — extended local outbox bridge (candidate, partial)

The extended staging adapter connects the existing curriculum, chapter/content/
page and provenance-bound practice-quiz projections to the existing opaque ID
mapping and durable hierarchy-aware outbox. It remains intentionally separate
from active profile/progress workers: their existing explicit consent covers
only those two categories. No new permissions are enabled. The bridge requires
the intersection of independently verified server scopes and fresh local
consent; digital_content additionally requires curriculum. The caller must
validate the exact grant/host/student and provide a fail-closed current-consent
predicate. It will not invent a student mapping. The local bridge is not an
authorization authority, and no upload is performed by it.

Parent IDs must already have a local mapping, and the existing Outbox eligibility
checks continue to enforce actual acknowledged parent ordering. Only known IDs
with explicit journal evidence can become tombstones. The source scan and
journal reconciliation use one SQLite transaction; independent Outbox commits
may survive an interrupted scan and are idempotently reconciled on retry.
Cross-grant pending records are deferred, not reassigned. Bounded quiz page
cursors do not advance when a page is deferred or interrupted. A completed scan
is not an upload acknowledgement; create a new bridge on each retry. A missing
student/curriculum is not itself evidence for a delete.

Smart Exam projection exists but is deliberately not routed to this bridge until
host/backup provenance is verified. Existing legacy quiz records are not adopted.
The full curriculum/content scan is not paginated; chunk and cursor size
constraints still need large-history handling. The isolated debug worker and
15-minute fallback remain unchanged, so automatic extended-category staging
and online upload are NOT active. Approval of an app-themed consent change,
receiver pagination and Study Saathi structured display parity, safe cross-device
delete/restore reconciliation, and real Firebase tests are activation gates.

Validation: isolated Android instrumentation fixture added for the scope
intersection, complete hierarchy -> outbox -> acknowledgement -> exact
deduplication, private path exclusion and known page tombstone after deletion.
Local javac compilation of the bridge and real dependent code against Android/
SQLite/Firebase API jars (temporary generated BuildConfig stand-in) passed;
the exact consent intersection and parent requirement were executed on JVM.
Android instrumentation runtime and live delivery remain untested.
