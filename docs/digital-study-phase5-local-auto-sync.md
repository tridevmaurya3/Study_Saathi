# Phase 5.9C — approved consent UI and automatic local staging

The approved design is implemented as a compact, custom app-themed Material
dialog in Connected Apps, with the bundled Family Hub icon, exact student and
verified requester identity, category tiles, curriculum prerequisite, and
disabled Smart Exam category. The action is intentionally labeled **Confirm &
stage test**, not start live sync: this debug step stages local synthetic data
only. No extended educational records are uploaded. Existing profile/progress
Start test sync is unchanged. The user must explicitly choose the extended test
action and confirm categories; the app verifies the active grant, exact
recipient's existing access pointer and approved requester document before
display and again after confirmation. The stored consent is bound to the same
host/owner/student/recipient/link. No real device visual comparison has been
performed.

The dedicated extended local worker has no network constraint and no publisher.
It uses the generation-fenced receipt and matching current accounts to stage
allowlisted records only into the existing private outbox. The active online
pilot runner remains explicitly limited to profile/progress. Local capture
uses immediate work, Room table invalidation debounce and 15-minute periodic
WorkManager fallback. At startup the registered consent receipts are recovered;
the old observer remains separate. A bounded quiz history scan persists a
generation-bound local cursor after successful pages, restarting from zero
after the last page so updates are not permanently skipped. Partial/deferred
pages are retried by later scans; no automatic assignment of legacy quiz rows.
Curriculum/content full scan and large-history segmentation remain pending.
Android force-stop and delayed work still follow OS restrictions; process
recovery and actual offline execution have not been device-tested.

Pause, sign-out and confirmed revoke remove extended consent receipts and
cancel tagged work with existing pilot controls. The original source data
and queued copies remain as before on pause; confirmed disconnect uses the
existing grant cleanup. An already-started local queue action may complete
before revocation. Remote revocation when offline cannot be observed instantly;
cached receipts allow local staging only, never network publication. Failure
to remove consent storage on disk remains an exceptional recovery condition.
No production config/rules/paid service is changed.

Remaining: safe Smart Exam host/backup provenance, receiver pagination and
structured rendering parity, complete remote deletion/revision safeguards,
actual emulator/device tests, and an explicit approved publication rollout.
Do not present candidate local staging as production automatic sync.

Validation: new instrumentation assertions cover generation-bound cursor
persistence/replacement and revokeAll; Android CI must build the changed
worker and UI. The previous 5.9B build succeeded. This phase does not claim
instrumentation or visual runtime success merely from a compiled APK.

Local source-level javac compile of the changed family classes (including
dialog, worker, pairing panel, scheduler and real integration dependencies)
against installed Android/AndroidX/Firebase API jars passed after adding the
required cached annotation/lifecycle/Guava jars. Temporary stand-ins for
generated R/BuildConfig and project-specific Room/UI classes were used;
this is not a full Gradle build, resource check, or device render.
