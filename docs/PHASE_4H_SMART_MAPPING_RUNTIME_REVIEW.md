# Phase 4H — inactive runtime implementation
This is code preparation only. DO NOT deploy the new Worker or publish candidate rules.
The earlier PHASE_4H_TRUSTED_AUTHORIZATION_REVIEW report describes the previous checkpoint.
Production Worker, URLs, rules, Firebase users, old links, source database, backups and keystores
are unchanged. No paid plan or Google Cloud service identity is provisioned by this commit.

## Flow implemented
Family Hub owner opens Permanent mapping & study sync, loads permitted children, explicitly
selects a child and creates a 2-minute offer code. Study Saathi parent selects an existing local
student, checks the code, explicitly selects profile/progress scopes and consents. Student label
is shared only on the one-time review screen regardless of continuing profile scope. Study uses
a separate opaque student namespace and an exact same-account link/access pointer; existing
pointers are never replaced. Family reviews the exact pair, scopes and source-selected label,
then explicitly approves the request. Both one-time codes are consumed on the server.
Study rechecks the approved mapping, then explicitly enables 15-minute work (OS scheduling may
delay execution). The job is generation and local opt-in fenced, uses a no-backup consent marker,
reads only profile name/grade/board and aggregate completed/total lesson count. A revoked or
unavailable authority denies future payload access; local pause cancels new-feature work only.
Family dashboard is read-only with timestamp, refresh and explicit revoke. No PDFs, notes,
quiz details, curriculum or backup data are sent. No student is created or merged.

## Background authority and deployment boundaries
A dedicated **separate** read-only IAM service account in the ORIGINAL Family Firebase project
must be narrowly provisioned with a custom role containing only firebaseauth.users.get (no Admin
role, no token creation, no password hash permission, no database/Firestore IAM permissions).
This permission is project-wide user metadata read, not UID-scoped; code strictly restricts the
lookup to the fixed owner UID. Credential theft would have project-level account-read risk.
Review organization policies/key management and actual permitted scopes before provisioning;
if the permission or service-account keys are unavailable on the current project, STOP rather
than upgrading billing or broadening access. The Worker uses short JWT assertions and Google
OAuth over HTTPS, discards the response after extracting exact live owner validSince and Google
subject, and binds these to the original signed owner consent. Owner-account disable/revocation
or relink blocks future calls. The existing shared-user token verifier checks live identity and
Firestore exact documents via Firebase rules. A separate normal Firebase Auth reader (new UID,
email verified, strong random password) is required for the exact V3 projection. Never reuse
an existing Firebase user. Only server secrets, never APK, repository, terminal outputs or chat.
No existing Worker secrets are changed. No service-account key generated in this work.

The review-only candidateReaderRules function generates a separate candidate from a FRESH
complete rules backup. It excludes the new reader UID from every pre-existing read/write rule,
then gives only that reader an exact family/owner V3 GET using the original grant/role checks.
This preserves old callers' logical predicates, but **must be independently reviewed and
emulator-tested against the current real rules**; do not publish the prior snapshot or output
without review. No Firestore production rule changes have been prepared or published.
Verify a fresh active same-account link is allowed under actual shared Firebase rules.
Auth + RTDB + Firestore are independently checked, not a cross-project atomic transaction;
a change in the middle of an in-flight request is an unavoidable bounded race. Previously
viewed data cannot be remotely erased. Local pause cannot retract an already in-flight network
request. Confirm retention/privacy policy before allowing real student summaries; revoked
generations are inaccessible through all public endpoints but their isolated historical summaries
remain in the new DO unless separately cleaned.

Worker: wrangler.smart-mapping-pilot.toml sets SMART_MAPPING_ENABLED=false,
SMART_MAPPING_ORIGIN="", workers_dev=false, preview_urls=false; no production deployment,
no imports into current Worker. Apps: SmartMappingTransport.ENABLED=false in both; actual
menu/dialog opens a disabled page while the feature is not approved for activation.
Future activation requires explicit separate build flag/code review, Worker runtime tests,
fresh rules review, correct server secrets and independent owner approval, then signed updates.
This pilot is exact same-Google-account only. Separate-account/SSO delegation is not enabled.
No paid-plan activation, availability guarantee or billing changes. Free tier quotas and runtime
availability must be checked before activation, especially OAuth and repeated Firebase reads.

## Test results and limitations
- 33 Node candidate tests: cryptographic synthetic IAM lookup, owner pin, offer/accept/review,
  receipt replay, exact pointer and grant, active source and owner status, CAS, revocation,
  scope limitation, disabled HTTP routes and reader rule generator.
- 83 existing Worker regression tests (local previous exact Worker snapshot).
- 12 prior pure JVM mapping/review tests in each Android package, plus 2 new Study worker
  identity/consent fence tests, using the local JUnit-compatible reflection harness.
- 11 modified/new Java files parsed via JDK compiler syntax parser; no Android SDK/Gradle
  installation in this work environment. NOT an Android dependency/type/build test or signed APK.
- Reader candidate generated only in memory from prior review snapshot, NOT evaluated in
  Firebase emulator; no live service credentials, Cloudflare deployment or real DO/HTTPS test.
  No Android UI/device test performed. Do not treat source test pass as production readiness.

Recommended next local combined verification: both Android assembleDebug/testDebugUnitTest,
Node all smart-member-*.test.mjs and prior Worker tests with --test-concurrency=1,
candidate Worker wrangler --dry-run and local isolated DO HTTP tests, then fresh Firebase
emulator-rule regressions using fabricated users. No paid CI job deliberately triggered.
