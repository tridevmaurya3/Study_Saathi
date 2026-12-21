# Family Registry membership bridge — Phase 2 client contract (not activated)

Server source: Family_Hub main, cloudflare/family-registry-bridge/.
The Worker verifies and reads original Family Hub membership using both independent
Firebase ID tokens. See its README for endpoint schema and pilot safeguards.

No client endpoint is enabled here. No change to Firebase options, original authentication,
Room, current student profiles, backups, shared Firestore rules or digital study sync.
Do not use the membership response as an access grant or cache it. No permanent binding
or guardian/student access is created yet.

Phase 3: obtain original Family Hub Firebase token and shared-project token using a
supported, explicit account-linking flow that preserves the original UIDs. Both tokens
must identify the same verified Google subject within this person's verification; different
family members may use their respective distinct Google accounts. The original Hub
membership is independently verified at the server. No name/email matching, no account
creation or silent account switch. Do not implement automatic import or allow real records
until explicit guardian-to-child grants and server-enforced revocation have been tested.
