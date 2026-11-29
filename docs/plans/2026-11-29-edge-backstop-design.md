# Edge backstop (B1, B3): design memo

**Status:** built 2026-11-29 as `ConsoleErrorController` (see Decisions).
**Closes:** standards known gap "No edge handler or backstop (B1, B3)"; follow-ups C14.

## Problem

Nothing in the app catches an exception that every handler let through. The code has no
`@ControllerAdvice`, `@ExceptionHandler` or `ErrorController`, so Boot's `BasicErrorController`
answers with its default 500 page, and no count goes up. P7 says every edge has a backstop, and
B3 says that backstop counts only what nothing else counted, so each backstop count is a defect.

Three paths reach the container's `/error` dispatch today:

1. A handler method throws, from any `@Controller` in the seven `*-console` modules or in the app.
2. A JTE template throws while rendering. The handler has already returned by then, so
   `HandlerExceptionResolver`s and `@ControllerAdvice` never see it. This is the repo's most
   common real 500 (stale jars, "cannot find symbol").
3. A filter throws (`LoginRateLimitFilter`, `IdentifyRateLimitFilter`, the security chain).

`/error` is already `permitAll` in `SecurityConfiguration` (line 61), so a failing page behind a
login is not bounced to `/login`.

## Constraints

- **P1 / P7:** the user gets a defined response, never Boot's Whitelabel page or a stack trace.
- **B3:** never count what was already counted. That means `throwWhenInvalid()` refusals
  (`InvariantViolationException`, or the supplied refusal of `throwWhenInvalid(level, refusal)`)
  and failures a `catch` noticed and then rethrew or wrapped (J3).
- **M15:** the backstop is itself a handler, so it notices once at most.
- **J3:** the name is the call that failed. The backstop does not know that call, so its name has
  to say *where* (J6) without unbounded cardinality.
- **M6 / M7:** no log line, and nothing touches Micrometer outside `Metric`.
- **Shared layout trap** (memory): the error page must not depend on `layout/page.jte` model
  attributes. A page that fails inside the layout would fail again while reporting it.
- **Existing refusals stay as they are.** The image 503 with `Retry-After`, the `?error=` and
  `?limit=` redirects, and `notFound(...)` pages are answered inside the handler and never reach
  the backstop. `ObservedAccessDeniedHandler` counts first and then calls `sendError(403)`, which
  reaches `/error` as a status with no exception, and that must not be counted again.

## How it knows a throwable was noticed

The other choices depend on this one. Two candidates:

- **(a) By type.** Treat `InvariantViolationException` as noticed. This is simple, but it misses
  `throwWhenInvalid(level, refusal)` refusals and every exception a `catch` noticed and rethrew.
  Those would be counted twice.
- **(b) Kernel records it (recommended).** `Observer` keeps a weak identity set of the
  throwables it has counted. `countError(...)` adds `failure`, and `throwWhenInvalid` adds the
  exception it throws. A new `Observer.wasNoticed(Throwable)` walks the cause chain, so a
  `WRAPPED` exception is covered by its noticed cause, and Spring's `ServletException` wrapper is
  covered too. The set is about 15 lines in `kernels/framework` and holds no strong references.
  It does need a synchronized `WeakHashMap`, which is the kernel's first piece of shared mutable
  state. Throwable keeps `Object` identity equality, so the set is identity-based for free.

A J2 decision that escapes uncaught (observed at `WARN`, then `DuplicateEmailException` reaches
the edge) is still counted by the backstop under (b). That is correct: the edge has no mapping
for the refusal, and the user got the fallback page instead of the refusal message.

## Options for the handler

### A. `@ControllerAdvice` only

One `@ExceptionHandler(Exception.class)` in the app. It knows the `HandlerMethod`, so it can name
the handler. **Against:** it misses paths 2 and 3, so template and filter failures still reach
Whitelabel uncounted. That breaks B3's "every edge is covered".

### B. A replacement `ErrorController` at `/error` only (recommended)

One `@Controller` implementing `ErrorController` in `apps/management-console`, next to
`ObservedAccessDeniedHandler`. It replaces `BasicErrorController`, because Boot backs off when
one is defined. It reads `jakarta.servlet.error.exception` (plus Spring's
`DispatcherServlet.EXCEPTION`) and the status.

- **An exception that was not noticed:** `noticeError(name, e, Handling.SWALLOWED)`, then the
  fallback response. The name is `unnoticed` plus the first `com.naturalist` stack frame's
  `Class.method`, for example `ConsoleErrors.error.unnoticed.InsectsController.identify`. The
  frame set is bounded by the code base and says where to add the missing notice. The
  `exception` tag already carries the exception's class.
- **An exception that was noticed:** the fallback response with no count.
- **No exception, status 403 / 404 / 405 / 400:** a plain status page with no count. The 403 was
  counted by `ObservedAccessDeniedHandler`. Counting Spring's own 4xx answers is an open question.
- **No exception, status 5xx:** someone called `sendError(500)`, which counts like an unnoticed
  failure under `unnoticed.status500`.
- **Response already committed** (a template that failed midway): count it and write nothing.

It covers paths 1–3 with one class and one mapping.

### C. Both A and B

The advice names the `HandlerMethod` exactly, and the error controller catches the rest. **Against:**
there are two handlers to keep apart under M15, and the stack-frame name in B already points at
the handler in path 1.

## What the user sees

The fallback is a self-contained page: a static HTML string or a JTE template with no layout and
no model. It says that something went wrong on our side and that it has been noted, and links to
`/`. A request whose `Accept` header lacks `text/html` (images, the identify JSON) gets the status
with an empty body. The status is **500**, because 200 would let Cloudflare and browsers cache a
failure as success. "A user never sees a 500" is read as "never sees Spring's 500 page".

## Where it lives

`apps/management-console`, package `com.naturalist.console.web`. It is the composition root, and
there is exactly one `/error` mapping per servlet context. A `*-console` module cannot own it,
since any of them would claim it for all seven. When a second deployable or a bus appears, the
class moves to `adapters/spring-runtime`, and the bus listener gets its own backstop then (there
is no bus today).

## Enforcement

B3 is a **Tool** rule. Two checks would cover it. An ArchUnit or slice test asserts that the
app's context holds exactly one `ErrorController`, and that it is ours. A test per path (handler
throws, template throws, filter throws) asserts the count and the 500 page.

## Recommendation

**Option B plus noticed-tracking (b).** One class in the app and a small kernel addition. It
covers handler, template and filter failures, never double counts, and the name says where.

## Open questions for Pat

1. Is **500 with a friendly page** the right reading of "a user never sees a 500", or do you
   want 503 or 200?
2. Should the name carry the **first `com.naturalist` frame**, or stay a fixed
   `ConsoleErrors.error.unnoticed` with only the `exception` tag?
3. Should Spring's own 4xx answers (unmapped path 404, 405, a 400 from type conversion) count at
   `INFO` under `status404` and so on (B1: what callers ask for)? Or should they stay uncounted?
4. Is a **weak identity set** in `Observer` acceptable as the kernel's first shared mutable state?
   The alternative is to mark the throwable with a suppressed sentinel, which mutates the
   exception and shows up in stack traces.

## Decisions (Pat, 2026-11-29)

- **Option B, without noticed-tracking.** One replacement `ErrorController` at `/error` in
  `apps/management-console`. It counts **every** exception that reaches it, whether or not
  something upstream already noticed it: "counting an exception multiple times is fine, each
  counter should be tagged by the class and method, that should allow us to estimate the code-path
  which lead to the exception." There is no weak identity set in `Observer`, the kernel stays
  stateless, and B3's "count only what nothing else counted" is replaced by this ruling in the
  standards.
- **Name:** the backstop notices under `unhandled.` plus the first
  `com.naturalist` frame's `Class.method` (bounded by the code base), `Handling.SWALLOWED`. ("unhandled": no handler mapped it; it may well have been noticed upstream too.)
- **Response:** 500 with the self-contained friendly page (no layout, no model); an empty body
  for a non-HTML request; nothing written when the response is already committed.
- **Spring's own 4xx** (unmapped 404, 405, a 400 from conversion) are counted at `INFO` as
  `status404` / `status405` / `status400`. A 403 from `ObservedAccessDeniedHandler` arrives with no
  exception and is answered, not counted again.
