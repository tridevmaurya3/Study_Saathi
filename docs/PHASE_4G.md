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
