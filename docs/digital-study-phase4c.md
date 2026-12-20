# Phase 4C — isolated pairing test flow (not production)

Both apps now contain actual request/approval/status/disconnect calls for an explicitly configured named Firebase app. Default configuration and all release builds remain disabled. Existing app login, backup, Firebase projects and production rules remain unchanged.

## Test setup (owner or administrator only)
Create a separate Firebase test project, register both Android application IDs as distinct Android apps, enable Email/Password Authentication, create two verified test accounts (distinct UIDs), and create Firestore. Use only synthetic students/data. Review and test the isolated candidate rules in Study Saathi before publishing to this **empty test project**, never replace either existing app's production rules with the standalone candidate. Production activation additionally requires reviewed App Check enforcement, rate limits, matching production rules, and device tests.

On each project's local.properties, add the following locally (do not commit it):
```
DIGITAL_STUDY_ENABLE=true
DIGITAL_STUDY_PROJECT_ID=<same dedicated test project ID>
DIGITAL_STUDY_APP_ID=<this Android app's Firebase application ID>
DIGITAL_STUDY_API_KEY=<this app's Firebase API key>
```
Use a debug build. Each existing app's default Firebase project must differ from the integration project. The named Firestore client uses memory-only caching. Sign in to the integration account explicitly; passwords are not stored by the app, and signing out here does not affect the default app login. The integration Firebase Auth SDK persists its own authentication session.

## Pairing
1. In Study Saathi parent mode, select a student and the permitted categories. Sign in with the verified source integration account, create a private 32-character invite (10 minute expiry).
2. In Family Hub, sign in using a different verified integration account, paste the code and submit a request. Self-pairing is denied, because a same-UID recipient would otherwise have owner-level data access.
3. Back in Study Saathi, review requests, select exact verified email, confirm sharing. A single Firestore transaction verifies owner, student, original scopes and requester, and activates the link plus access pointer. The candidate rules require both together.
4. Both sides may check server status by code and disconnect. Recipient access through the revoked link is denied by rules; the source-side disconnect removes the corresponding pending queue where present. Keep invite code private; entering the code again is required after leaving the screen. No links are logged or saved by this UI.
5. A successful pairing still does not publish digital records. The outbox scheduling, change-capture, receiver displays, automatic remote-revocation cleanup and production setup remain pending. Do not use actual student data in the test project. The source identity key is namespaced by project and integration owner: `projectId:ownerUid` for local student mapping, raw owner UID only for server authorization/outbox ownership.

## Tests
Emulator rules tests cover forged/unverified accounts, self-pairing, atomic approval, scoped records and revocation. Android CI verifies compilation and JVM tests; actual sign-in/pairing UI requires a configured test project and Android device.


## Same-account owner pilot
The named Firebase connection can use the host Google identity. Both apps must select the same verified Google subject in their own host session and the isolated integration session. Study Saathi selects a synthetic student and Profile and/or Progress, then explicitly creates its owner connection and starts test sync. Copy the private owner connection code into Family Hub and use Add approved link. Different-account invitations still require a different UID and the original approval flow. The self connection cannot grant access to any third-party identity or extended categories. Disconnect stops link-based UI and sync; it is not a revocation of the authenticated account's own Firestore ownership rights. Dedicated test project only; validate the emulator and two-device tests before any release. Original app configurations and data remain separate.


## Private signed release pilot
Normal release builds remain disabled. For a private locally signed update only, set DIGITAL_STUDY_ENABLE=true and DIGITAL_STUDY_RELEASE_TEST=true, configure the dedicated study-saathi-family-connect project, and add DIGITAL_STUDY_TEST_EMAIL_SHA256 (lowercase SHA-256 hex of the verified host Google account email, trimmed and lowercased). The hash is a local build restriction, not a substitute for server authorization; do not distribute the private APK. Keep original google-services.json, package and release signing key unchanged. Create a fresh synthetic profile named exactly Integration Test Student. Only fixed synthetic Profile/Progress rows are published under an isolated local mapping. No restored record contents or scanned assets are exported. Different-account pairing and same-account owner links use existing verified grants. Disable the local flag and rebuild the normally signed release to exit this test. Do not publish this private build to users.
