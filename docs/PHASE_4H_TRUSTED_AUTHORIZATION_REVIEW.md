# Phase 4H — inactive trusted authorization review

This commit is **not an activation, a deployed Worker, a migration or a production rules change**.
Do not deploy, publish rules, create service users, or add credentials from these files.

## What is implemented
- TrustedMappingAuthority checks configured pilot family, owner and shared UID (never email matching),
  verifies Firebase user tokens with the existing cryptographic + live-account verifier, reads the
  V3 directory projection and the exact same-account link/access pointer. Firestore requests use the
  shared user's Firebase ID token, so rules apply; no IAM/Admin token. Service-reader experimental
  proposal proof uses a dedicated Firebase Auth password user and exact V3 GET. It is not sufficient
  for payload access. A failed/missing proof has no fallback to local cache.
- MappingServiceCandidate requires source consent, one 2-minute proposal, owner review receipt,
  explicit approval, and two reciprocal transactional uniqueness indexes. Approval consumes the
  receipt atomically. Existing grants and source records are never edited.
- Candidate profile/progress summary has only name, grade, board, completed count, total count.
  Publish uses generation and sequence CAS; read and publish both require both fresh user tokens.
  No PDF, lessons, notes, backup or other family data are read. Revocation retains tombstones and
  prevents the previous summary generation from being returned. Already delivered data cannot be
  remotely erased. Cross-project authorization is fresh per operation, not a cross-database atomic
  transaction; grant changes during an in-flight request remain a consideration.
- MappingReviewFlow models select/review/pending/mapped/revoked/disabled/unavailable UI states,
  rejects expired or mismatched acknowledgment and clears on session change. It is not an
  Android screen, not connected to networking, and not an authority.

## Blocking security requirement before activation
A scoped RTDB reader sees rule-enforced owner membership and grant, **but cannot prove that the
original owner's Firebase Authentication account has not been disabled/revoked**. No service
credentials have been created. Do not give a reader broader root access, use the owner's
password/refresh token, attach a broad Admin credential, or bypass Firebase rules. A separately
reviewed and tested trusted background owner-account authority is still necessary; until that
exists, both owner and shared tokens remain mandatory for payload reads/writes. The candidate
reader is only used during proposal validation, not as standalone approval or sharing authority.

Before a reader could be provisioned, inspect the current complete live RTDB rules for broad
ancestor/other-root access (rules cascade); isolate it and review a minimal read-only rule at the
exact pilot projection preserving all existing owner/grant checks and no write permissions.
Do not publish a draft. No Firestore service account is needed for the same-account pilot.
This design uses existing Firebase Authentication, RTDB, Firestore and Worker primitives; actual
availability and quota depend on plan and project configuration. No paid plan enabled.

## Remaining integration
- Review and test trusted owner-account authority for background operation, exact reader rule and
  cross-project revocation behavior using emulators/synthetic accounts.
- Add bounded authenticated HTTPS endpoint and actual Durable Object runtime integration (not
  imported by existing Worker); rate limits, retention and real runtime tests required.
- Wire actual mapping/consent dialogs on both Android apps, local opaque student/link selection,
  a generation-fenced scheduler and Family Hub read-only dashboard. Do not auto-create or remap
  students. Current model alone is not a functional UI or an automatic sync worker.
- Test Android builds, release signatures, device upgrade and controlled end-to-end pilot before
  separately authorized deployment/rule publish. Existing workers remain unchanged. Future
  different-account/SSO flow needs a separate explicit delegation protocol.

## Local checks
20 Node mapping/authority/service tests (synthetic HTTP and transaction doubles), 83 tests of
existing Worker snapshot, 12 pure JVM tests in each Android package (24 total), using a simple
JUnit API-compatible reflection harness. These are not an Android Gradle/CI build, actual
Firebase/DO runtime verification or real device test. No production data or secrets used.
