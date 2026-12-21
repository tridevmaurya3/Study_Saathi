# Secure Education Registry — Phase 4A
This is an isolated local draft validator and fictional UI review, not a production registry or access grant.
No writes to original Firebase, shared Firestore, Room or preferences; no new token transport.
No existing session, pairing, permissions, backups, profile IDs or Worker configuration are changed.
The optional source readiness check reads existing original Firebase data only for a verified owner, displays aggregate profile-role counts, and never copies contact fields. The SDK may use cached data: readiness is not proof or authorization.
The preview explicitly labels its built-in synthetic rows; opening/closing it never creates or deletes a student.

## Draft model
Use the existing (familyId, profileId) identity, separate from authentication UID.
Only a currently active owner may review an explicit binding; no name or email matching.
A guardian needs an explicit bound active OWNER_ADMIN or GUARDIAN account and a GUARDIAN profile.
A child profile can have no login. Adult membership alone is not guardian permission.
Reject foreign identities, duplicate accounts, duplicate bindings, duplicate edges, inactive family/member, inconsistent roles.
The validator is not a security boundary: caller-provided input is untrusted. A valid review has no access and is not saved.

## Future server-side plan (not implemented)
Dedicated isolated owner-managed Education Registry with explicit per-child relations and revision.
No full familyProfiles collection or private health/contact data goes to the shared project.
Read only minimal permitted label/relationship values, validate current original membership and exact account binding at every access.
Server-side authorization and revocation, direct-read denial, replay and cross-family tests must pass before enabling real directory or production sharing.
Separate cross-device challenge, scoped user consent and verified recipient; never relay Firebase ID tokens between devices.
Study Saathi mapping must be transactional and additive, retain current local IDs and createdAt, reject conflicts, never infer by name.
BRIDGE_ENABLED remains false. Existing integration remains synthetic-only.
