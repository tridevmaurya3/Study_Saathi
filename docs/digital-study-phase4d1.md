# Digital Study integration — Phase 4D1 (isolated pilot)

Only the explicitly configured, separate debug integration Firebase project is supported. Use synthetic student data, two verified integration identities, and an active approved link. No production activation or rules deployment is included.

Study Saathi: explicit Start test sync schedules network-constrained immediate and 15-minute WorkManager periodic jobs (interval is an Android minimum, not a delivery guarantee). Each job checks the host account, integration identity, active grant, access pointer and exact local student identity. Only allowlisted profile and learning progress columns are captured; original scans, PDFs, images and file references are not sent. Existing sync and Room data are unchanged. Durable outbox receipts avoid re-sending acknowledged snapshots and preserve expected revisions. Up to eight queued operations are attempted per run. Pause cancels future work; revocation disables new server access. Status displays local pending/blocked and last confirmed upload.

Family Hub: enter the approved link and open shared profile & progress. The receiver observes manifests while foregrounded and verifies current server grant, pointer, payload chunks and SHA-256 before displaying. It shows at most 25 records per scope; no import into existing family records. Screens clear on stop, sign-out, revocation and unverified connection.

Not yet included: immediate source database change events, source deletion tombstones, bulk history pagination, curriculum/books/chapters/OCR/quiz/results, reverse writes, production deployment, device end-to-end verification. The Android test uses isolated synthetic data. The periodic mechanism is eventual sync; the receiving listener updates when server writes arrive.
