# Phase 3A: local readiness checks (no network verification)

This is not production sharing. The deployed Worker remains disabled. No changes to old
Firebase rules, legacy pairing, original UIDs, backups, Room schema or existing sync.

Family Hub: Connected Apps > Study Saathi. The existing private release/test screen gate
still applies. The new Check family account readiness button compares the two existing
local session identities (expected Firebase projects, verified Google providers and subjects).
A matching result only says server verification is pending; it is not a membership proof.
It never retrieves/sends ID tokens, writes any data, signs users out, switches or links
accounts. Different members may each use their respective Google accounts; a mixed pair
does not prove a single person's identity.

Study Saathi: Connected Apps contains a local mapping preparation card. Select the existing
student and check the candidate; a fresh local read must find exactly the same profile ID
and creation identity. No remote child identity is assumed, no profile created, no binding saved.
Existing pilot student selection is retained. Readiness is not an entitlement.

Future work: a separately authorized, reviewed network verification pilot must obtain
both project-scoped Firebase ID tokens on explicit user action and securely verify the
current Family Hub membership at the server. Do not use a Study Saathi original token as
a Family Hub token, pass tokens through intents/clipboard/chat/QR, or create a replacement
UID. Keep BRIDGE_ENABLED=false until a controlled test plan and authorized client flow are
ready. Remote directory, explicit guardian/child grants, mapping persistence, production
scope enforcement and relayed cross-device verification are not implemented here.
