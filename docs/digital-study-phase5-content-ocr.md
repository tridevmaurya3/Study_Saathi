# Phase 5.5 — digital chapter, content and OCR projection (candidate)

The candidate capture reads exactly the existing digital export contract columns
from school_book_chapters, school_book_chapter_contents and
school_book_chapter_pages. All three queries follow the book/subject/curriculum
relationships back to the exact local student ID and creation time and share a
consistent SQLite snapshot. Capture requires both curriculum and digital_content
scopes; this does not grant new access or verify a server grant. Stable local
identity and parent keys use the existing row ID and creation time mapping
convention. Unverified legacy timestamps fail closed. Local row IDs and
timestamps are identity inputs only, not exported fields.

Chapter descriptions, learning objectives, multilingual introductions,
explanations, examples, terms, summaries and question fields are included.
Digital pages retain numeric page order/source page number and raw OCR text.
Original scan/image/PDF fields, source file references, persistent image paths,
source page references JSON and binary columns are not selected.

Practice questions and exercises are parsed and rebuilt from known educational
text and nested question/option/child keys. Unrecognized keys are not exported;
unknown structures or malformed/over-nested data fail closed. Legacy plain
exercise text is preserved as an array entry. Known source labels are accepted,
but arbitrary source metadata is discarded. Detected private file references
and encoded asset markers in retained text are rejected, including decoded JSON
strings. This is not a general PII detector or proof that arbitrary free-form OCR
contains no sensitive text. Before activation, validate review/consent behavior
for OCR and supported exercise variants (including unknown structures).

The canonical serialized projection is validated with the existing UTF-8 chunk
encoder (up to 2 MiB, 16 chunks; no silent truncation) before handing a record to
the sink. Android cursor-window limitations or rejected oversized records still
need a user-visible recovery and further large-content segmentation strategy.
The sink is an internal candidate: it is not wired to Room observation,
WorkManager, live Outbox, Firebase or receiver rendering; chapter/content/page
deletion evidence, backup/restore reconciliation, cross-device deletion safety,
pagination, approved consent UI, and end-to-end tests remain pending. No schema,
production rules, release configuration, permissions, or UI changed.

Validation: added isolated instrumentation cases for exact student scope,
parent mapping, stable identity updates, private column exclusion, structured
exercise field filtering and decoded reference rejection, cancellation, zero
timestamps, and multilingual chunk round-trip. Local JDK/Android SDK compile
and synthetic SQLite checks verify the exact SQL and current entity column
allowlist; plain-text reference rejection and the Unicode chunk/hash checks were
also executed on the JVM. Android JSON/SQLite runtime tests and real cloud
delivery remain unexecuted without a device/emulator.
