# Phase 4H — permanent member mapping and automatic study sync contract (inactive)

## Acceptance status

The existing Phase 4G owner-approved directory exchange is a one-time
read-only verification, not a permanent mapping grant. This change adds
an offline, side-effect-free candidate policy shared by the two Android
projects. The server-side evaluator and atomic two-index ledger adapter are also kept
separate from any production Worker entrypoint. LIVE_ENABLED is false. No new live route,
database write, background job, student migration, backup format, Firebase
rules change, credentials or storage is introduced by this commit.

The candidate checks exact immutable family/owner/shared/guardian/child
IDs, existing opaque student and pairing-link IDs, explicit consent on
both sides, exact live Family grant revision and Shared Firestore access
pointer. Only profile and progress are candidate scopes. It denies
duplicate active mappings, stale revisions, unapproved scopes and missing
proof. Revoking a mapping produces a new-generation tombstone rather than
deleting the source student or historical records. Retrying the exact
approved plan is idempotent. No name/email/class matching or raw Room row
IDs are permitted in the inter-app contract.

The Java and Node policy tests and serialized transaction-double tests are
candidate-level only. The ledger is designed for transactional storage and
maintains both uniqueness indexes and append-only history, but has not been
connected to actual Durable Object storage. They do not provide a trusted
resolver or actual publisher/reader integration. Cross-project verification
and real runtime transaction isolation remain unverified. Both app clients must continue to treat
all live directory rows as **Not mapped**. Existing separately approved
pairing and outbox behavior is unchanged.

## Existing components to reuse

* Study Saathi: DigitalStudyIdentityStore (existing opaque student identity),
  DigitalStudyPairingRepository (separate active pairing with explicit scopes),
  DigitalStudySyncWorker, DigitalStudyChangeSync and existing outbox/retry.
* Family Hub: LiveDirectoryOwnerStore (original Family project, owner grant),
  DigitalStudyLinkHandles and DigitalStudyPairingPanel (separately verified
  existing shared-project access), existing read-only study dashboard.

Do not add a duplicate sync engine or overwrite original profile/record IDs.
The first live rollout should only link an existing student, explicitly
approve profile/progress, not automatically create students, publish
curriculum/content/quiz records, or change class/history.

## Required authority before activation

Family Hub's owner grant is in the original Family Realtime Database.
Study's pairing/access pointer and records are in a different Firebase
project's Cloud Firestore. The current Shared UID can be the same for
both mobile clients; it does not establish the original Family owner
role. Neither an app-created document nor a repeated read-only directory
preview proves continuing cross-project consent. Firestore Rules cannot
consult the other project's original RTDB grant. The existing Worker
requires the original Family user's ID token for directory review/finalize;
the background publisher does not have it, and retaining it or the refresh
token is not an acceptable workaround.

Before implementation can be considered production-complete, approve a
trusted backend authority and its minimal access strategy (no full admin
credential stored in either app). It must independently read/revalidate
the original Family grant and shared pairing/access pointer, authorize
only the exact identity binding, perform unique mapping+generation changes
atomically, and enforce authorization on every new publish/read. Client
consent submission is not authoritative evidence. A server-only writer
needs narrow access; do not assume Firebase Admin credentials are scoped
by client security rules. A shared authority migration is an alternative,
not part of this change. Neither credential provisioning nor migration is
authorized by the current candidate.

After selection: connect and runtime-test the candidate storage/uniqueness transaction and
implement the trusted authorization adapter, additive review-only rules, UI with explicit
selection/review/unlink, integrate existing WorkManager/outbox and reader
behind deny-by-default gates, and test concurrent remapping, deletion/revoke,
replay, offline/restore, account switching and actual two-device sync.
Prove immediate access revocation for the new path; never treat local
mapping state or previously downloaded data as current authorization.
Existing approved links must not be silently revoked or widened.

Reference:
- https://firebase.google.com/docs/firestore/security/rules-conditions
- https://firebase.google.com/docs/firestore/security/rules-query

No activation, live rules publication, credentials, or production Worker
deployment is included.
