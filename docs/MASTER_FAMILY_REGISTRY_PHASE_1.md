# Master Family Registry — Phase 1 foundation

This additive module is deliberately not connected to live sharing, production authentication,
or database writes. The existing digital study private release pilot, pairing, revocation,
and backup/restore remain unchanged. No data migration is required for this commit.

## Identity and ownership
- Master person identity is the pair of existing Family Hub family ID and cloud profile ID.
  IDs are opaque and case-sensitive; labels, email, phone and names are not identity keys.
- A sign-in account is distinct from a person profile. Existing confirmed active membership
  is a prerequisite for account binding, not evidence of parental responsibility.
- Education children/guardians are explicit profile roles and future per-child relationship
  grants, not inferred from OWNER_ADMIN or another membership role. A child can exist
  without login. A guest/adult gets no automatic education access.
- The phase-one projection rejects foreign/duplicate profiles and inactive or duplicate
  account bindings. The planner rejects collisions, stale local identities and foreign
  family links; it requires explicit confirmation before a new existing-student mapping.
  READY is a plan, not permission or a persisted mapping.
- Existing Study Saathi local profileId and createdAt identify a candidate local row.
  A later migration must retain all dependent academic data and apply an atomic unique
  mapping; never recreate, overwrite, or join existing students by their names.
- School, grade, medium, subjects and learning progress remain Study Saathi-owned.
- Mapping is not a data-sharing grant. All selections and inputs are untrusted on clients.

## Before enabling production
1. Establish a server-authoritative bridge between the original Family Hub membership
   backend and shared integration project, with explicit approved UID/profile and
   guardian/child links. Revalidate both the invoking identity and current family
   membership, reject cross-family guesses and do not publish unrelated Family Hub PII.
2. Implement minimal authorized directory, mapping review, explicit confirm/create,
   local unique persistence and migration tests. Preserve existing local profiles and UID.
3. Integrate per-child and per-scope server-side authorization with the existing sync
   engine. Revoke access on membership or grant removal and clear displayed shared caches.
   No new profile access from legacy pairing or unapproved membership alone.
4. Validate security in emulator against deployed rules, including direct malicious reads,
   membership removal, stale grants, same/different accounts, and offline/reconnect.
   Configure secure production authorization and rollout only after approval.
5. Keep private release synthetic-only gating unchanged until these checks and production
   release review pass. Do not manually edit live existing data, disable security rules,
   or replace original Firebase configuration.
