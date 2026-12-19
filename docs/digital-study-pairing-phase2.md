# Cross-app pairing phase 2 (candidate, not deployed)

The source owner signs in to a shared integration Firebase project; the receiving app
must use a verified Auth account in that same project (not merely the same email in its
own project). Existing Study Saathi and Family Hub projects, user records and backup
routes are untouched. All data transfer stays disabled.

1. Source maps a student locally to a durable random 128-bit opaque ID; offers only explicit
   category permissions: profile, curriculum, digital content, progress and quiz results.
2. Source opens a short-lived 128-bit random pairing invite, communicates it privately.
3. Target submits a request using the verified integration account. The source owner
   sees the server-verified requester email and selects the exact account.
4. Only the source owner may select a pending request and activate that one recipient.
   The recipient cannot select their own permissions. Either party can revoke.
5. A revoked invite cannot be reused. Reconnection requires a new invite.
6. No data path is allowed by this candidate. A subsequent phase must implement
   per-record field and type validation, grant checks, size limits, tombstones,
   owner/student mapping and cache removal on revoke. Never reuse legacy workspace
   credentials or trust a client-supplied app label as an access control.
7. Request codes should be transmitted privately, never in logs or analytics.
   Rate controls and App Check for both clients must be reviewed before deployment.

The Java repository is not wired to UI yet. The candidate rules file is standalone
for the emulator only; it denies all existing application paths. Do not publish it
as a complete replacement. In a later reviewed change merge just the isolated match
and helper functions with the live rules, validate old routes and test all denied cases.

Emulator only (from repository root, with Firebase CLI and Node installed):

    npm install --prefix tests/firestore-pairing --ignore-scripts
    firebase emulators:exec --only firestore --project demo-digital-study-pairing --config firebase.pairing-emulator.json "npm --prefix tests/firestore-pairing test"

The demo project ID is mandatory; do not use production credentials for this test.
