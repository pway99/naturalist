# Password Reset (launch 5.4) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A "Forgot your password?" link on the login page that lets a naturalist set a new password by email, ending every live session of the account.

**Architecture:** An app-layer `PasswordResetCommand` (rate limits, password rules, encoding) over the existing `AccountCommand.beginPasswordReset` / `resetPassword`, and a `PasswordResetController` with two pages, mirroring `RegistrationTransaction` / `RegistrationController`. The one domain change: `resetPassword` returns the account's login email so the app can call `AccountSessions.endAll`.

**Tech Stack:** Java 25, Spring Boot 4 / Security 7, JTE, the kernel `Observer` and `Resilience` facade.

**Spec:** [`docs/plans/2026-11-30-password-reset-design.md`](2026-11-30-password-reset-design.md)

## Global Constraints

- Reset links last 1 hour (`RESET_TTL`, already in `AccountCommandImpl`); copy says "one hour".
- Password rules reuse `RegistrationTransaction.MIN_PASSWORD_LENGTH` (8) and `MAX_PASSWORD_BYTES` (72, UTF-8 bytes).
- Links are built from `EmailProperties.publicUrl()` (`naturalist.email.public-url`), never from the request.
- The request page answers every non-error outcome with exactly: "If that email has an account, we've sent a link to reset your password. It works for one hour."
- Invalid/expired/used/suspended → exactly: "This reset link is invalid or has expired." plus a link to `/reset/request`.
- Login notice for `/login?reset`: "Your password has been changed — please sign in."
- Rate limits, taken before any validation or BCrypt work: `POST /reset/request` spends `auth.reset.client` 3 / minute per `ClientKey`, then `auth.reset` 60 / minute system-wide; `POST /reset` spends its own pair, `auth.reset.redeem.client` 10 / minute per `ClientKey`, then `auth.reset.redeem` 600 / minute system-wide (sized like `auth.login`, to bound BCrypt), so junk-token posts never spend the budget that sends recovery mail. (Final-review ruling, 2026-11-30.)
- No `var`, no star imports, no `*Service` names, `Observer` not `requireNonNull` (bean constructors excepted), no credential names (CLAUDE.md non-negotiables).
- Work on branch `feature/password-reset` in a worktree; installs there use `-Dmaven.repo.local=<worktree>/temp/m2`. Stage, don't commit — Pat commits.

## Review Focus

1. **Enumeration by timing.** Sending mail (SMTP) only for a known email makes that response slower. The controller hands the send to Spring's `TaskExecutor` so both answers return without waiting on mail. Test: Task 3, `request_sendsMailOffTheRequestThread`.
2. **A failed password rule must not burn the token.** Mismatch / too short / over 72 bytes are refused before `resetPassword` runs, so the same link still works. Test: Task 2, `reset_refusedPassword_leavesTokenUsable`.
3. **An attacker's live session survives the reset.** Test: Task 3, `reset_endsSessionsSignedInWithTheOldPassword`.
4. **A suspended account resets anyway.** `resetPassword` already refuses (`accountActive`); the page must show the invalid-link message, not a 500. Test: Task 3, `reset_suspendedAccount_showsInvalidLink`.
5. **`POST /reset` as a BCrypt-burning endpoint** with junk tokens. Covered by its own `auth.reset.redeem(.client)` pair (final-review fix). Tests: `reset_overClientLimit_isRefused`, `reset_overRedeemClientLimit_answers429`.

---

### Task 1: `resetPassword` returns the login email

**Files:**
- Modify: `domains/accounts/accounts-api/src/main/java/com/naturalist/account/AccountCommand.java:68-73`
- Modify: `domains/accounts/accounts-core/src/main/java/com/naturalist/account/AccountCommandImpl.java:220-243`
- Test: `domains/accounts/accounts-core/src/test/java/com/naturalist/account/AccountCommandImplTest.java`

**Interfaces:**
- Produces: `String AccountCommand.resetPassword(String rawToken, String newPasswordHash)` — returns the reset account's `email()` (its login). Javadoc says why: the caller ends that login's sessions.

- [ ] **Step 1: Extend the existing test** `resetPassword_setsNewPasswordHash`: capture the return and add `assertThat(returned).isEqualTo("resetme@example.org");`
- [ ] **Step 2: Run it, expect a compile failure** — `mvn -pl domains/accounts/accounts-core -am test -Dtest=AccountCommandImplTest -Dsurefire.failIfNoSpecifiedTests=false`
- [ ] **Step 3: Change the signature in both files; return `reset.email()`.** No other implementers exist (checked: only `AccountCommandImpl`).
- [ ] **Step 4: Run the test class, expect PASS.**
- [ ] **Step 5: Stage** both main files and the test.

### Task 2: `PasswordResetCommand` and its rate limits

**Files:**
- Create: `apps/management-console/src/main/java/com/naturalist/console/account/PasswordResetCommand.java`
- Modify: `apps/management-console/src/main/java/com/naturalist/console/resilience/ResilienceConfiguration.java` (two `RateLimiterConfig` beans + a javadoc bullet beside `auth.register`)
- Test: `apps/management-console/src/test/java/com/naturalist/console/account/PasswordResetCommandTest.java`

**Interfaces:**
- Consumes: `AccountCommand.beginPasswordReset(String)`, Task 1's `String resetPassword(String, String)`, `PasswordEncoder`, `Resilience`, `RegistrationTransaction.MIN_PASSWORD_LENGTH` / `MAX_PASSWORD_BYTES`.
- Produces (package-private `@Component`, `@Resilient(name = PasswordResetCommand.RATE_STRATEGY)`):
  - `static final String RATE_STRATEGY = "auth.reset"`, `CLIENT_RATE_STRATEGY = "auth.reset.client"`
  - `Optional<String> request(String clientKey, EmailAddress email)` — permits (client, then global, observed `withinClientRate` / `withinRate` at WARN exactly as `RegistrationTransaction.register` does, throwing `RateLimitExceededException`), then `arguments` `emailAddress(email, "email")`, then `accountCommand.beginPasswordReset(NamedValues.value(email))`. Returns the raw token.
  - `String reset(String clientKey, String rawToken, String rawPassword, String confirmation)` — same permits; then `arguments`: `notBlank(rawToken, "rawToken")`, `notBlank(rawPassword, "password")`, and when not null `atLeast(length, MIN, "password.length")`, `atMost(utf8Bytes, MAX, "password.bytes")`, `isTrue(rawPassword.equals(confirmation), "password.confirmation")` → `throwWhenInvalid()`. Then encode and return `accountCommand.resetPassword(rawToken, hash)` (propagates `InvalidTokenException`).
  - Observer: `Observer.forClass(PasswordResetCommand.class, Observer.MonitoringMode.ALWAYS)`, one `forMethod` per method.
- Rate-limit beans: `authResetRateLimit()` → `new RateLimiterConfig("auth.reset", 60, Duration.ofMinutes(1), Duration.ZERO)`; `authResetClientRateLimit()` → `("auth.reset.client", 3, …)`. Comment: each request may email an address, so the same mail-bombing bound as sign-up.

Test class: `@SpringBootTest` (mock-data profile, as the other console tests), autowire `PasswordResetCommand`, `AccountCommand`, `AccountQuery`, `PasswordEncoder`. Each test uses its own client key (`"198.51.100." + counter`) and its own email, registering the account with `accountCommand.register(email, encoder.encode("old password 1"))`.

- [ ] **Step 1: Write the failing tests**
  - `request_knownEmail_returnsToken` — `isPresent()`.
  - `request_unknownEmail_returnsEmpty` — `isEmpty()`.
  - `request_overClientLimit_isRefused` — 3 calls pass, the 4th throws `RateLimitExceededException` whose strategy is `auth.reset.client`.
  - `reset_returnsEmail_andSetsPassword` — returns the email; `encoder.matches("new password 1", account.passwordHash())`.
  - `reset_refusedPassword_leavesTokenUsable` — `"short"`, `"x".repeat(73)`, and mismatched confirmation each throw `InvariantViolationException` whose violation names end with `password.length`, `password.bytes`, `password.confirmation`; afterwards a valid `reset` with the same token succeeds.
  - `reset_usedToken_isInvalid` — second `reset` with the same token throws `InvalidTokenException`.
  - `reset_overClientLimit_isRefused` — 4th `reset` call from one client (junk tokens) throws `RateLimitExceededException`.
- [ ] **Step 2: Run, expect compile failure** — `mvn -pl apps/management-console -am install -DskipTests -Dmaven.repo.local=<worktree>/temp/m2` once (Task 1 changed an api), then `mvn -pl apps/management-console test -Dtest=PasswordResetCommandTest -Dmaven.repo.local=<worktree>/temp/m2`
- [ ] **Step 3: Implement the class and the two beans.**
- [ ] **Step 4: Run, expect PASS**; also run `ResilienceComplianceTest` (the `@Resilient` marker must reach the facade).
- [ ] **Step 5: Stage.**

### Task 3: Controller, pages and the login link

**Files:**
- Create: `apps/management-console/src/main/java/com/naturalist/console/account/PasswordResetController.java`
- Create: `apps/management-console/src/main/jte/reset-request.jte`, `apps/management-console/src/main/jte/reset.jte` (look of `verify.jte`: `.auth-container` / `.auth-card`)
- Modify: `apps/management-console/src/main/jte/login.jte` (label "Email", `<a href="/reset/request">Forgot your password?</a>` under the button, `passwordChanged` notice in the `.logout` style)
- Modify: `apps/management-console/src/main/java/com/naturalist/console/HomeController.java:27-50` (`@RequestParam("reset")` → model `passwordChanged`, fixed text, the value never rendered)
- Test: `apps/management-console/src/test/java/com/naturalist/console/account/PasswordResetFlowWebMvcTest.java`, `.../PasswordResetChallengeWebMvcTest.java`

**Interfaces:**
- Consumes: Task 2's `request` / `reset`; `ChallengeGate` (action `"reset"`), `ClientKey.of(request)`, `EmailSender`, `EmailProperties`, `AccountSessions.endAll(String)`, `org.springframework.core.task.TaskExecutor` (Boot's `applicationTaskExecutor`).
- Routes:
  - `GET /reset/request` → `reset-request` (email field, Turnstile widget when `challenge.siteKey()` is set, `sent=false`).
  - `POST /reset/request` → challenge first (UNAVAILABLE: 503 + `Retry-After: 30`; failed: re-render with the registration wording); `RateLimitExceededException` → 429 + `Retry-After: 60`, "Too many requests right now — please try again in a minute."; `InvariantViolationException` → re-render "Please enter a valid email address."; otherwise, if a token came back, `taskExecutor.execute(() -> emailSender.send(...))` with link `publicUrl + /reset?token=…` and body saying it works for one hour and can be ignored if not requested; render `sent=true` with the fixed sentence.
  - `GET /reset?token=` → blank token: invalid message; else form with hidden token, `password`, `confirmation` (`minlength` 8).
  - `POST /reset` → `reset(...)`; violations → re-render the form with the token and a message naming what is needed (8+ characters / at most 72 characters / the two passwords must match); 429 as above; `InvalidTokenException` → invalid message; success → `accountSessions.endAll(email)` then `redirect:/login?reset`.
- `/reset/**` is already `permitAll`, which also matches `/reset`; `Referrer-Policy: no-referrer` already applies site-wide. No `SecurityConfiguration` change.

Flow test: `@SpringBootTest`, the `RecordingEmailSender` pattern of `RegistrationFlowWebMvcTest`, plus a `@TestConfiguration` `@Primary TaskExecutor` that is a `SyncTaskExecutor` so mail is visible at once; per-test client address as in that test.

- [ ] **Step 1: Write the failing tests**
  - `loginPage_offersResetLink_andAsksForEmail` — body contains `href="/reset/request"` and `>Email<`.
  - `loginPage_showsPasswordChangedNotice` — `GET /login?reset` contains the fixed notice.
  - `request_knownAndUnknownEmail_renderTheSamePage` — both 200, bodies equal, contain the fixed sentence; exactly one mail sent, to the known email, body contains `http://naturalist.test/reset?token=`.
  - `request_sendsMailOffTheRequestThread` — with a recording `TaskExecutor` instead of the sync one (nested `@TestConfiguration` in its own test class if simpler), the send is submitted to it, not run inline.
  - `resetLink_GET_doesNotRedeem` — GET the emailed link twice, then `POST /reset` succeeds.
  - `reset_success_redirectsToLogin_andNewPasswordWorks` — redirect `/login?reset`; `formLogin().user(email).password(new)` authenticated; old password unauthenticated.
  - `reset_endsSessionsSignedInWithTheOldPassword` — sign in with the old password, keep the `MockHttpSession`; reset from a fresh session; a GET of an authenticated route with the old session redirects to `/login?expired`.
  - `reset_badPassword_reRendersWithToken` — short password: 200, form still carries the token, message mentions 8 characters.
  - `reset_usedOrUnknownToken_showsInvalidLink` and `reset_suspendedAccount_showsInvalidLink` (`accountCommand.suspend(name)` first) — 200, the fixed invalid message, link to `/reset/request`.
  - `anonymous_canReachBothPages` — unauthenticated GETs of `/reset/request` and `/reset?token=x` are 200.
- Challenge test (mirror `RegistrationChallengeWebMvcTest`'s scripted `ChallengeVerifier`): failed → re-render, no mail, no token minted; unavailable → 503.
- [ ] **Step 2: Run both classes, expect FAIL** (404s / missing templates).
- [ ] **Step 3: Implement controller, templates, login and `HomeController` changes.**
- [ ] **Step 4: Run both classes plus `RegistrationFlowWebMvcTest` and the `HomeController`/login tests, expect PASS.**
- [ ] **Step 5: Stage.**

### Task 4: Gates and review

- [ ] **Step 1:** `mvn verify -pl domains/accounts/accounts-core,apps/management-console -amd -Dmaven.repo.local=<worktree>/temp/m2` — BUILD SUCCESS. (`PackagedJarIT` needs the standing DB; it must pass, which proves the two new templates are in the jar.)
- [ ] **Step 2:** `mvn install -DskipTests -Dmaven.repo.local=<worktree>/temp/m2 && mvn rewrite:run -pl domains/accounts/accounts-api,domains/accounts/accounts-core,apps/management-console -Dmaven.repo.local=<worktree>/temp/m2` (no `-q`, no trailing command); keep its fixes, resolve every marker by hand, rerun only if you edited.
- [ ] **Step 3:** the credential grep from CLAUDE.md returns nothing.
- [ ] **Step 4:** after Maven has finished, dispatch `observability-reviewer` with `checkout`, `base: main`, `pin` = `git diff main -- '*/src/main/java/*' | git hash-object --stdin`; fix main-section findings until `No findings`. Report only unsettled findings and "Existing code" rows to Pat.
- [ ] **Step 5:** update `docs/plans/2026-11-05-public-launch-work-plan.md` row 5.4 and `docs/work-tracker.md` (5.4 built, on branch, awaiting merge). Stage; Pat commits and merges.
