# Accounts

The pure-authentication domain: login by email, self-registration, email verification,
password reset, suspension. It knows nothing of naturalists; the `NaturalistName ↔
AccountName` link belongs to the naturalists domain.

## Vocabulary

- **Account** (`NamedEntity<AccountName>`): an email login with a password hash, an
  `AccessLevel` (`BROWSE_ONLY` or `VISION`) and an `AccountStatus` (`ACTIVE` or `SUSPENDED`).
- **EmailVerificationToken** (`Entity<EmailVerificationTokenId>`): a single-use secret for one
  `TokenPurpose` (`VERIFY_EMAIL` or `RESET_PASSWORD`). Only its hash is stored, and it is
  consumed on redemption.
- **Lapsed registration**: an account never verified, still `BROWSE_ONLY` and `ACTIVE`, whose
  every verification token has expired. Purged in batches.

## Invariants

- **An unrecorded email verification reads as false.** `Account.emailVerified` is a primitive
  `boolean` by design (the M16 domain-doc exemption). An account with no verification on record
  is unverified: it has no VISION access, and its registration lapses and is purged.
- **A token is answered the same however it fails.** An unknown token, a stored token that fails
  its invariants, the wrong purpose, a consumed token and an expired token all throw the one
  unchanged `InvalidTokenException`. Only the metrics tell them apart.
- **Login fails closed.** Only an account that holds its own invariants resolves to a login. One
  that fails them is refused as not found and counted at WARN.
- **Admin actions and token redemption fail closed.** `grantVision`, `revokeVision`, `suspend`,
  `reinstate` and token redemption never change or redeem against a stored account that fails its
  invariants: it is refused like a missing one (`AccountNotFoundException`, or the one
  `InvalidTokenException`), counted at ERROR as `account` (Pat, 2026-12-10).
- **A suspect lapsed record is still purged.** A lapsed account that fails its invariants is
  counted and purged with the rest. Only one with no name is left out, since the deletes address
  accounts by name.

## Observability

`accounts-core` observes in `MonitoringMode.ALWAYS` (M11): accounts are the attack surface, so
valid decisions are counted too, as the baseline the anomalies stand out against.
`AccountCommandImpl` is the reference for observing decisions before a refusal.
