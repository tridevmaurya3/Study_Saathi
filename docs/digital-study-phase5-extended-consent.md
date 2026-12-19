# Phase 5.9B — extended consent receipt and local staging fence (partial)

A new private no-backup AtomicFile receipt records the exact project, owner,
host, grant code, student, recipient, local profile ID and creation identity,
version, confirmed category list, creation time and random generation. The
confirmation accepts only explicitly selected, verified extended categories;
digital_content requires curriculum. Unknown, duplicate, or unauthorized
categories are not silently adopted. The receipt cannot authorize a server
write. It is separate from the current pilot subscription, and readback after
atomic persistence is required before a candidate can be used. On load,
malformed/unknown-version or different binding receipts fail closed.

The candidate extended staging factory requires the existing receipt and
matching verified server binding/scopes. It checks that receipt's immutable
generation and current account predicate for each individual outbox staging
action, under the same lock as receipt replacement/revocation. A replaced or
revoked receipt cannot authorize subsequent new queue entries. A staging action
already inside this lock can finish. No existing pending work is deleted by
receipt revocation. This does not implement a remote publication fence; future
activation must independently revalidate grant/pointer and local consent for
each network write. Pause/sign-out/disconnect must revoke these receipts before
an extended observer/worker is enabled. Existing pilot behavior is unchanged.

A proposed consent dialog preview was created using the current Study Saathi
theme colors, card measurements and bundled Family Hub artwork; it is a
programmatically drawn design mock, not an Android runtime screenshot. It
separates verified quiz history from unavailable Smart Exam result delivery
and shows the curriculum prerequisite and digital-only warning. The UI itself
has not been implemented or pushed; owner approval is required before UI work.
No extended receipts are issued by current app UI; no extended worker or
network delivery is activated. Receiver pagination/rendering parity, Smart
Exam host provenance, bounded capture, recovery and device testing remain
activation gates. No production config, data schema or backup changes.

Validation: added Android instrumentation cases for restart, account/recipient/
student identity, scope narrowing, generation replacement, revocation and
corrupted receipt; extended hierarchy fixture now uses actual consent receipt
and tests revocation. Local javac against installed Android/Firebase/SQLite
API jars with a temporary BuildConfig stand-in passed; JVM executed exact
binding/self-recipient checks. AtomicFile Android runtime tests are not
claimed passed until instrumentation execution.
