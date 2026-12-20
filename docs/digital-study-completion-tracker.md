# Integration progress tracker — Phase 6.3J

This is a normalized implementation checklist derived from the eight named
initial user phases and outstanding requirements, not a claim that the original
roadmap assigned these later numbers. Later numbers are tracking work packages.
Completion means the whole listed acceptance gate, not merely that a class exists.
The current isolated candidate cannot be called production-ready.

| ID | Work package | Status | Verified implementation / outstanding gate |
| --- | --- | --- | --- |
| 1 | Contract and projection foundation | Complete (foundation only) | Existing typed scope/field allowlist and JSON contract; later transport guarantees tracked separately. |
| 2 | Private pairing and permission grant | Partial | Expiring invite, request, approval, verified UID, revoke; real multi-account test pending. |
| 3 | Canonical record transport | Partial | Revision, UTF-8 chunks, SHA-256, manifests, tombstones; rules/emulator/device validation and cross-device identity pending. |
| 4A | Durable outbox | Partial | Immutable FIFO, retry, receipt, dedup, blocked status; recovery and actual runtime validation pending. |
| 4B | Receiver foundation (tracking description) | Partial | Profile/progress read path verified by 4D1 documentation; original standalone phase specification not recovered, full receiver pending. |
| 4C | Isolated pairing UI and auth | Partial | Named debug project, existing auth preserved; actual dedicated Firebase setup and end-to-end pending. |
| 4D.1 | Debug profile/progress pilot | Partial | WorkManager, live receiver, status, pause/disconnect and integrity; not production or device-verified. |
| 4D.2 | Automatic event sync | Partial | Room event debounce, offline staging, restart, retry, explicit profile deletion and periodic fallback; Android/device/force-stop recovery testing pending. |
| 5.1 | Curriculum/subject/book projection | Partial | Exact identity joins, allowlist and stable local keys; activation and runtime pending. |
| 5.2 | Curriculum deletion journal | Partial | Transaction-bound explicit cascades; restore and multi-device reconciliation pending. |
| 5.3 | Hierarchical receipts | Partial | Parent-aware mapping and nondestructive v3 outbox upgrade; real migration/runtime verification pending. |
| 5.4 | Hierarchy scheduler | Partial | Parent-first upserts, child-first tombstones, retry dependencies; server cross-device deletion invariant pending. |
| 5.5 | Chapter/pages/OCR | Partial | Allowlisted structured fields, exercise projection, chunking; parity, large content, source-dependent figures pending. |
| 5.6 | Smart Exam and page/chapter deletion | Partial | Summary projection, exact student identity, new device-local host/digest provenance and deletion markers; exact single-attempt provenance lookup and queued source-mapping/payload preflight candidate added; separate owner-approved Smart Exam local consent, exact save event, generation-bound Smart Exam history cursor and local staging worker wired; runtime and online activation pending. |
| 5.7 | Secure quiz history | Partial | New quiz provenance, bounded keyset, legacy exclusion; restored/cross-device history and legacy reconciliation pending. |
| 5.8 | Extended outbox bridge | Partial | Bridge for curriculum, content and bound quiz, no active worker hookup; Smart Exam host provenance candidate added; consent and active worker hook pending. |
| 5.9 | Category consent and automatic extended capture | Partial | Pilot publication boundary, approved extended consent dialog, generation-fenced receipt, local-only Room/WorkManager staging and quiz cursor; separate consent-bound network publication worker and extended FIFO selector connected behind closed gate; five policy tests and eight selector SQL assertions passed. A source-preflight blocked summary can now become eligible only when the exact previously approved payload is reapproved under the same receipt-bound mapping. Extended revision fence rejects later identical-hash revisions; network conflicts remain blocked. Smart Exam separate local consent and staging wired (nine JVM policy tests passed), full blocked-head resolution, transaction-bound summary approval-withdrawal journal and acknowledged-only tombstone capture added; blocked predecessor reconciliation, bounded content backfill and device recovery remain; no expanded live sharing yet. |
| 6.1 | Family Hub pagination and shared data reader | Partial | Bounded server-only keyset pager wired into current read-only profile/progress pilot; live selected-page refresh and scope dropdown, before/after account/grant/pointer verification. Device/Firestore verification, multi-student and full scope filters pending. |
| 6.2 | Structured OCR/Chapter rendering parity | Partial | Owner approved previews with centered chevron; source-mirrored parser, 10 JVM parity fixtures and native read-only chapter renderer with page order and font controls added. Extended category/dashboard wiring, large chapter lazy reads, actual device parity and production activation pending. |
| 6.3 | Complete multi-student dashboard | Partial | Isolated account-bound encrypted link handle directory, exact active-link verification, scoped hierarchical category keyset and typed dashboard models; 23 JVM tests passed; approved compact native dashboard wired to the isolated profile/progress pilot with student selection, secure link registration, foreground lifecycle, pause and exact revoke. Extended UI explicitly disabled; full ancestor checks, four-payload bounded semantic chapter index and exact single-page read/native binding candidate added. Initial index scan still needs current v1 payload downloads; foreground extended candidate observer with exact grant/ancestor listeners, snapshot dedup and stale callback fencing, source-mirrored lesson summary grouping added. Native extended dashboard caller connected behind closed gate, manifest-only summary discovery and source parent/review approval capture predicate added; six emitted-SQL assertions passed. Extended online worker candidate with exact recipient, consent and server transaction fencing now wired behind closed gate; exact source-preflight retry and strict extended revision fence added; explicit summary withdrawal staging for an exact live receipt with no predecessor added (21 SQLite checks passed); actual remote withdrawal and changed-payload blocked head resolution, Smart Exam separate local consent/save-event/cursor/staging wired, online publication deliberately excluded; real Firebase/device checks and activation pending. |
| 6.4 | Reverse integration | Pending | Determine original permitted commands, keep source records read-only; obtain permission before expanded write behavior. |
| 7.1 | Dedicated debug end-to-end QA | Pending | Emulator, two devices, offline, deletion, conflicts, multi-account, revocation, Android 15/16. |
| 7.2 | Production auth/rules/App Check and rollout plan | Pending | Inspect production projects and test rules; migration/rollback approval before any change. |
| 7.3 | Firebase Spark optimization and quota report | Pending | Measure daily reads/writes/storage and rate limits, exponential backoff, quota failure recovery; no paid plan. |
| 7.4 | Release, backup and version compatibility | Pending | Real release build, restore/migration compatibility, old APK and preservation tests, approved production activation and post-rollout verification. |

Totals: 25 tracking packages; 1 complete (foundation only), 19 partial,
5 pending. Strict acceptance-gate completion is 1/25 = 4%; started or
complete = 20/25 = 80%. Neither figure is a measured percentage of effort
or live integration functionality. No package is counted complete solely
because a candidate was added. All production and end-to-end gates remain open.
