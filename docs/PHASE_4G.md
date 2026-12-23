# Phase 4G isolated candidate (not activated)
The existing production bridge and private release worker are untouched. No deploy
configuration, secrets or live Firebase rule changes are included. Firebase Spark and
Cloudflare Free remain unchanged.

The new domain service takes a **trusted authenticated, scoped read adapter**, not HTTP
input. It validates explicit V2 grant + reverse claim, owner, membership, role, revision,
selected children (1–4) and only reads name and role fields. Review and approval compare
a digest; receive consumes the request first, then re-reads authority and projection.
Only hashed request metadata is retained in the bounded in-memory test session. No
directory or raw credentials are persisted. The response is a snapshot, not continuing
access. Concurrent source changes after the final read cannot retract data already seen.

The emulator adapter uses two scoped authenticated synthetic test sessions; it is not
a production authorization mechanism. Family Hub's owner cannot read another user's
private users/{uid} root and the Study shared ID token cannot authorize Family RTDB.
Before activation, implement and review a narrow consume-time authority with real
identity verification, request/session binding, revocation, fresh source authorization,
transactional SQLite-backed DO metadata, rate controls, expiry cleanup and a separately
approved rule merge. Do not persist Family ID tokens, use an unrestricted service
account, weaken existing rules or pass raw profile objects. The worker shell returns
503 even with an enabled flag. It must not be deployed as a functional live endpoint.
The app screens are debug-only fictional rehearsals; no release entry, network client,
grant mutation or actual student mapping. Phase 4H and data sync remain out of scope.

## Online finalization candidate
The new owner-only path verifies existing shared and original Family tokens with the
same linked Google subject and configured UIDs; an original Family password session
still must have the verified Google link per V2. The requester never gets the Family
token. Source reads use only the request-scoped original owner token against the fixed
Family RTDB project origin, V2 grant, claim and approved leaf paths. No privileged key.
Two projections and final grant/membership recheck are performed immediately before
finalization. This is not an atomic RTDB snapshot: a source change after its last read
may race delivery; strict atomic source authority is still an activation gate.

The SQLite DO retains bounded metadata (HMACs, state and expiry), no names or tokens.
Family Hub must finalize while the Study receiver is actively waiting (12 seconds);
if either disconnects or the DO restarts the pending receive cannot persist a directory.
A later reconnect must reauthorize; no approved result cache. A single transaction
consumes the request, replay denied. Rate control and alarm expiry are included.
This narrows the first pilot to a single owner who is also the recipient; different
guardians are not enabled. The loopback runtime has fake identities and source only.
Public worker remains permanently disabled. No real endpoint, release UI transport,
grant mutation, live rule merge, actual mapping or deployment is ready yet.

## Atomic source and Android client candidate
The V3 **draft only** node holds a minimal owner-created projection: grant revision,
guardian ID/name and at most four selected child IDs/names. It is deliberately
separate from the real profile, backup, grants and study roots. Rules on its own
read path check the current owner identity, active membership, V2 grant and claim,
exact child IDs, roles and names in the same RTDB rule evaluation. Stale projections
cannot be read. No broad parent read or fallback leaf authority. The owner can
delete a stale projection after revoke; no live persistence has been enabled.
This eliminates the mixed-read race in the older leaf adapter at source read time.
A change *after* that read and before network delivery cannot retract a snapshot;
the verified online consumer must never treat it as continuing access.

Android role-bound protocol (start/review/long poll/finalize/cancel/reject) and
HTTPS exchange candidates are separate from private release and old integration.
The live origin is blank and liveAvailable() is hard false. No actual token,
network call, directory write or mapping is enabled in either APK. Actual owner
permission editing/projection creation and app-themed live screens must still be
wired and tested before activation. Study may only send its shared token, never
its original Study token or the original Family token.

## L1–L4 private pilot candidates (not activated)
Owner self-grant planning, original verified owner checks, revision/claim writes
and separate V3 projection writes are prepared in Family Hub. Server rules are
authoritative; SDK reads may be cached. Writes are one-shot scoped REST commands;
no offline write queue, unrestricted credentials, retry or source record mutation.
An ambiguous response requires re-reading the grant; a failed projection write
leaves the old revision unreadable, not a successful directory result.
The Android pilot screens use a separate protocol client, explicit confirmation,
QR/code review, polling, cancel/reject and ephemeral read-only result; no mapping.
Both app gates are compile-time false and origin/family empty. Existing local
rehearsal remains unchanged. The production candidate Worker is a new entry with a
blank compile-time approved origin and disabled deployment configuration.
Changing runtime variables alone cannot enable it; no local fake identities are
accepted through the public entry. No Worker deploy or live rule publish is done.
The existing rule merge helper is emulator-only; deployed rules must be exported
and separately reviewed before a real merge. Pilot needs actual owner and linked
shared identity approval, exact HTTPS origin and synthetic network smoke, verified
same-authority time/expiry and disconnect behavior, then separate deployment and
rules approvals. No claim that live Android/RTDB behavior has already been tested.

## Controlled owner pilot: approved origin preparation (still disabled)
The approved HTTPS origin is `https://family-live-directory-pilot.study-saathi-tridev-ai.workers.dev`.
This pins the hostname in code but is not activation authorization. Both apps
retain compile-time false activation and an empty family ID. The public Worker
retains a separate compile-time false activation lock; its deployment config
still has false flags, empty runtime origin and no public or preview route.
No production credentials, live Rules, deployment, data mapping or UID changes
are made by this source change. The initial pilot remains same-owner and
same verified Google subject only. Different accounts and future SSO require
a separately reviewed explicit identity link and authorization model.
Local synthetic tests are not proof of real HTTPS, live identity or network
disconnect behavior; these remain gates before any live activation.

## Step 39A: private signed release build preparation (not activated)
The ordinary Debug and Release builds remain disabled with empty pilot IDs. A private
Release build requires explicit Gradle opt-in (-PcontrolledOwnerPilot=true) and a local,
Git-ignored owner-pilot.local.properties file. Required keys: FAMILY_ID, SHARED_UID.
Use only the existing verified identities; invalid or missing values fail the opted-in
build, never print IDs. These identifiers are embedded in the private APK and are NOT
secrets or authorization; do not distribute the pilot APK or commit the local file.
Never include tokens, API keys or binding secrets in the pilot configuration.
The client checks the expected shared UID plus the existing same-Google
session checks. Firebase Rules and the Worker remain authoritative. No app ID, signing,
Firebase project, storage schema, backup or old integration is changed. Normal release
builds must omit the opt-in. No live rules or deployment is performed by this change.
The Worker hard approval lock remains false; a later separately reviewed activation
must authorize its exact scope and both apps. No real account test is asserted here.
