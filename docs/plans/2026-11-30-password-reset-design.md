# Password reset from the login page — design (launch 5.4)

Approved by Pat 2026-11-30. Source requirements: the slice-6 section of
[`2026-08-30-accounts-auth-redesign-design.md`](2026-08-30-accounts-auth-redesign-design.md) and row 5.4 of
[`2026-11-05-public-launch-work-plan.md`](2026-11-05-public-launch-work-plan.md).

## Intent

A naturalist who has forgotten their password finds a "Forgot your password?" link on the login page and
gets back into their own account by email. Decision A requires a real reset before the site opens beyond the
invited group (decision C).

## Goals

- A reset reachable from `login.jte`, working end to end with the logging `EmailSender` (no SMTP needed).
- No account enumeration: the request answers identically whether or not the email has an account.
- A successful reset ends every live session of the account (an attacker's session must not outlive the
  credential change).

## Non-goals

- Change-handle (still unscheduled) and a signed-in "change password" page.
- Any change to the `accounts` domain: `AccountCommand.beginPasswordReset` / `resetPassword` already exist
  and are tested.
- Marking an email verified because a reset link was redeemed.
- Student / teacher-run resets (young naturalists stay postponed).

## Anti-goals

- A GET that redeems the token (mail scanners would burn it, as they would `/verify`'s).
- A response, status, timing branch or message that tells a stranger whether an email is registered.
- A reset link built from the request's Host header.

## Approaches

1. **App-layer controller over the existing command, mirroring `RegistrationController`** — chosen. The
   domain side is complete; the work is a controller, two pages, the email and the login link, all following
   the patterns registration and verification already set (challenge gate, keyed rate limits, public-url
   links, GET-shows-form / POST-redeems).
2. Spring Security's one-time-token login (`oneTimeTokenLogin`). Rejected: it logs the user in by link
   rather than changing the password, and duplicates the token store `accounts` already owns.
3. Admin-only reset from `/admin/accounts`. Rejected: needs a human per forgotten password and does not meet
   decision A.

## Design

1. **Login page** (`apps/management-console/src/main/jte/login.jte`): add a "Forgot your password?" link
   to `/reset/request` under the Login button; relabel the "Username" field "Email" (sign-in is by email;
   the field name stays `username` for Spring's form login). Show a "Your password has been changed — please
   sign in." notice for `/login?reset`.
2. **`GET /reset/request`** — a form with one email field (plus the Turnstile widget when a site key is
   configured).
3. **`POST /reset/request`**:
   - Challenge first (`ChallengeGate`, action `reset`), before any rate limit or database work, as
     registration does (ADR-027 D7). Unavailable → 503 + `Retry-After`; failed → re-render.
   - Rate limits: a per-client and a system-wide limiter pair, `auth.reset.client` / `auth.reset`, shaped like
     `auth.register(.client)` in `ResilienceConfiguration`. Over the limit → 429 + `Retry-After`.
     Redeeming (`POST /reset`) spends a separate pair, `auth.reset.redeem.client` (10 / minute) /
     `auth.reset.redeem` (600 / minute), sized like login (final-review ruling, 2026-11-30).
   - A malformed email re-renders the form with a field error (format only — reveals nothing about
     accounts).
   - Otherwise call `beginPasswordReset(email)`. When it returns a raw token, email the link
     `<naturalist.email.public-url>/reset?token=…` through `EmailSender`, saying it works for one hour and
     that an unrequested message can be ignored.
   - Every outcome from here renders the same page: "If that email has an account, we've sent a link to
     reset your password. It works for one hour."
4. **`GET /reset?token=…`** — never redeems. Missing token → an explanatory page with a link back to
   `/reset/request`. Otherwise a CSRF-protected form carrying the token, with new password and confirm
   fields. `Referrer-Policy: no-referrer` covers it as it covers `/verify`.
5. **`POST /reset`**:
   - Server-side checks before encoding: the two fields match, at least 8 characters, at most 72 bytes in
     UTF-8 (BCrypt's limit) — the same rules registration applies. Failures re-render the form with the token.
   - Encode with the app's `PasswordEncoder`, call `resetPassword(token, hash)`.
   - `InvalidTokenException` / `InvariantViolationException` (unknown, expired, consumed, wrong-purpose
     token, or a suspended account) → one message: "This reset link is invalid or has expired," with a link
     to request a new one.
   - Success → `AccountSessions.endAll(email)` for the account the token belonged to, then
     `redirect:/login?reset`. No automatic login.
6. **Security configuration** — `/reset/**` is already `permitAll`; `/reset/request` and `/reset` must both
   match it. CSRF stays on.
7. **Observability** — an `ALWAYS` observer on the controller, as on `RegistrationController`; follow
   `docs/observability-standards.md` and run the observability reviewer before calling it done.

## Left to the builder

- Whether the reset routes live in a new `PasswordResetController` (proposed) or in
  `RegistrationController`.
- How `POST /reset` learns the account's email for `endAll` (e.g. `resetPassword` returning it is a domain
  change, so prefer reading it without touching the domain if possible; if the domain must change, keep it to
  that one return value and flag it).
- Template names and copy beyond the messages fixed above; `register.jte` / `verify.jte` set the look.
- Tests: `@WebMvcTest` slice tests in the style of `RegistrationFlowWebMvcTest` — identical response for
  known and unknown email, GET does not redeem, mismatched / short / over-72-byte passwords, invalid token,
  success ends sessions and redirects, rate-limit 429, challenge failure.
