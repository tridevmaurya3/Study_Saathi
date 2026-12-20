# Phase 6.3I — Smart Exam exact-source preflight (partial)

The existing Smart Exam store now supports a single exact attempt lookup
under profile ID, profile creation identity, host digest, attempt UUID and
the private SHA-256 provenance sidecar. It shares the validation routine
with the previous paged lookup; legacy, modified, malformed and other
identity results remain local. The original save and local list behavior
are unchanged. No new data is collected or uploaded.

A future receiver-bound drain can use the candidate exact source fence:
require an explicit current Smart Exam consent predicate, current student
mapping, exact attempt-to-record mapping, present Room student, a verified
source lookup, canonical allowlisted summary, and exact queued payload.
The comparator accepts equal integer/long values but rejects changed
values, extra/missing fields and type coercions. This is not authorization
by itself and is not connected to the current publication worker.

The existing owner-approved dialog still explicitly disables Smart Exam.
Two code-derived mock previews (Smart Exam unchecked by default and
selected) are provided separately for owner approval. No UI implementation,
consent expansion, automatic event trigger/staging, remote write, or
production Firebase changes in this phase. Existing quiz receipts cannot
enable Smart Exam. Extended publication gate remains false.
