# Parking Lot

Short entries (~5 lines each) for forks discovered mid-work and decisions in flight. Not loaded into conversation context — reference explicitly when working the relevant question. Entries move to [`parking-lot-resolved.md`](parking-lot-resolved.md) when the answer lands in code or a strategy doc.

**Shape per entry:** *what surfaced* / *when raised* / *where in the work it came up* / *blocking the current slice yes/no* / *resolution path if known*.

---

## PL-3 — Aggregate × CatalogEntity / Entity composition ADR

**Raised:** Pre-Phase-1b (rolled forward from old `Q0`).
**Where:** Identity model — `Aggregate` sits orthogonal to `NamedEntity` / `Entity`. A `Colony` (Apiary) or `NaturalistJournal` is an Aggregate (consistency boundary) but may also be a `CatalogEntity` (stable, named, referenced).
**Blocking:** Not currently — no aggregate-shaped work is in flight on the path. Becomes relevant if PL-1's resolution promotes `InsectSpecies` / `InsectGenus` / `InsectFamily` to true `Aggregate`.
**Resolution path:** ADR documenting how `Aggregate`, `CatalogEntity`, and `Entity` compose, before any aggregate root is implemented.

---

## PL-4 — IrrigationEvent repository adapter shape

**Raised:** Pre-Phase-1b (rolled forward from old `Q1`).
**Where:** Soil/Sensor backlog (no active slice).
**Blocking:** No.
**Resolution path:** Decide between PostgreSQL standard table, TimescaleDB hypertable, or separate time-series store. In-memory adapter is sufficient until RDBMS work begins.

---

## PL-5 — Elemental Sulfur amendment type

**Raised:** Pre-Phase-1b (rolled forward from old `Q2`).
**Where:** Soil chemistry domain; placeholder currently uses potassium sulfate.
**Blocking:** Blocks nitrogen status computation (PL-6).
**Resolution path:** Add a dedicated `ELEMENTAL_SULFUR` amendment type before that computation lands.

---

## PL-6 — Nitrogen status computation

**Raised:** Pre-Phase-1b (rolled forward from old `Q3`).
**Where:** Soil domain.
**Blocking:** No (no active soil work).
**Resolution path:** Needs biological amplification factor from Zone — cross-module dependency mediated through a `ZoneService` port.

---

## PL-7 — Plants growth form vs category

**Raised:** Pre-Phase-1b (rolled forward from old `Q5`).
**Where:** Plants domain.
**Blocking:** No.
**Resolution path:** `GrowthForm` enum (tree/vine/etc.); proposed categories — FruitTree, FruitVine, VegetableCrop, CoverCrop, OrnamentalWoody, PollinatorPlant. `PlantRole` as many-to-many. `SeedLineage` for the Italian Pear adaptation program. Entity model sketched, no Java written.

---

## PL-8 — Custom WH51 calibration

**Raised:** Pre-Phase-1b (rolled forward from old `Q6`).
**Where:** Sensor domain.
**Blocking:** No.
**Resolution path:** Factory calibration is for mineral soil; garden worm casting/coco coir blend reads 3–5% high. AD values usable for custom calibration curve. Deferred pending gravimetric correlation study.

---

## PL-9 — Event-based production adapter

**Raised:** Pre-Phase-1b (rolled forward from old `Q7`).
**Where:** Cross-domain (event sourcing question).
**Blocking:** No.
**Resolution path:** Append-only PostgreSQL tables for `AmendmentEvent`, `SensorReading`, `IrrigationEvent` as a middle path. Deferred; hexagonal architecture makes this a swap of adapters.

---

## PL-10 — `with*` mutator observability pattern

**Raised:** 2026-05-12.
**Where:** Surfaced while threading `namedEntityOrNull` through `InsectFamily`. Piloted on `InsectFamily.withEgg` in commit `150009d`:

```java
public InsectFamily withEgg(@Nullable EggStage value) {
    observer.arguments("withEgg", i -> i.namedEntityOrNull(value, "value"))
            .throwWhenInvalid();
    return new InsectFamily(name, …, value, …);
}
```

**The smell.** Today's `with*` mutators are plain constructors — they accept whatever the caller passes and return a new record. An invalid child entity (e.g. a `PupaStage` with a stale enum string from a downstream deserialiser) flows through `family.withPupa(stage).withEgg(…)` and only surfaces at the next insertion site, or worse, never. The InsectFamily pilot validates input at the mutation boundary instead, throwing `InvariantViolationException` immediately and surfacing the failure on the observer-framework dashboard.

**Blocking:** No. Phase 3 lands cleanly without it.

**Why it may earn its keep, despite the cost:**

- Each `with*` adds ~3 lines of Observer.arguments boilerplate.
- Each pattern adoption requires at least one new test confirming invalid input throws (and that valid input — including `null` for nullable fields — passes through).
- BUT — adoption gives **per-mutation control and awareness**: you know exactly when and where an object got into a bad shape, which is a real diagnostic win. The pattern's analogue in Pat's day-job framework caught a production bug (DB returned a String with extra whitespace that failed to deserialise to an enum); the dashboard metric pinpointed it in minutes where boundary-only validation would have surfaced it as a downstream EntityNotFoundException with no breadcrumb.

**Resolution path (when revisited):**

1. Decide scope: just the holometabolous-stage `with*` family across InsectFamily / InsectGenus / InsectSpecies, or every `with*` on every record project-wide?
2. Settle the Observer-source question. Today each pilot adds `private static final Observer observer = Observer.forClass(X.class);`. Acceptable; or possibly a thread-local / injected observer if dashboard metrics need consumer routing.
3. Write a "withFoo preserves Bar" round-trip test per mutator at the same time (catches the *other* silent failure — a `with*` method that drops an unrelated field, which the Lombok-`@With` discussion identified as an ongoing tax of the no-Lombok rule).

---

## PL-11 — `ResilienceNameValidator` belongs in `spring-runtime`

**Raised:** 2026-08-14.
**Where:** Shipped in commit `39e50d38` inside `apps/management-console` under `com.naturalist.console.resilience`. It is the `DomainServiceScan` shape — a runtime bridge reading a kernel marker (`@Resilient`, from `framework`) and turning it into Spring behaviour — so `adapters/spring-runtime/` is its home, with the `@Bean` registration staying in the app. `resilience-resilience4j` is ruled out: it would put Spring on the vendor bridge's classpath, which `adapters/CLAUDE.md` forbids. `ResilienceComplianceTest` stays in the app regardless — `@AnalyzeClasses` sees only the scanning module's classpath, so from an adapter it would pass vacuously.
**Blocking:** No. Correct behaviour today; the cost is a copy-paste when app #2 (sync daemon, importer, field-guide API) needs the same gate, which `apps/CLAUDE.md` forbids resolving by app-to-app dependency.
**Resolution path:** Move the class, make it public, genericise the error message (it hardcodes `ResilienceConfiguration.class.getName()`), and swap `Resilience4jResilience` for a stub in the test — adapter-to-adapter test deps are disallowed. Decide the lifecycle interface in the same change: `ApplicationRunner` needs `spring-boot` added to `spring-runtime`, narrowing that adapter from "any Spring context" to "Spring Boot"; `SmartInitializingSingleton` is spring-context only and fires during refresh, so the app dies before the web server binds rather than a moment after.

---

## PL-12 — Shared console module and the `page.jte` ownership inversion

**Raised:** 2026-08-14.
**Where:** Surfaced asking whether the resilience gates belonged in an adapter. Two distinct problems get conflated under "each console module defines its own dependencies". (a) *Pom duplication* — the genuinely universal set across all five `*-console` modules is only the `spring-boot-dependencies` BOM import, `spring-web`, `spring-context`, and test-scope `jte`; everything else is per-domain. A new artifact to carry four lines is the wrong shape; this is `dependencyManagement` in `domains/pom.xml` or a shared console parent, and each console currently parents to its *domain* pom, so it is a re-parenting decision. (b) *Shared code* — every domain console template calls `@template.layout.page(...)`, but `page.jte` lives in `apps/management-console/src/main/jte/layout/`. Five library modules render against a template owned by the app that composes them, which is why `page.jte` may reference only spring-web types and never app/security/servlet-api. That constraint is enforced by nothing but memory.
**Blocking:** No. Console modules build and render correctly today.
**Resolution path:** Treat (a) and (b) separately — (a) is a parent-pom change with no DAG edge. For (b), inventory the actual shared surface (`layout/page.jte`, `admin/nav.jte`, whatever the per-domain `EntityRefLinker` implementations share) before proposing a module shape; note that `insects-console` and `soil-console` already depend on `library-console`, so console-to-console coupling has started ad hoc and a shared module would need to say whether it replaces that.

---

## PL-13 — Parent-rank enrichment is gated behind an authority lookup that never hits

**Raised:** 2026-08-30.
**Where:** Surfaced debugging the `stagmomantis-californica` identification failure. `InsectIdentificationCommandImpl.generateEnrichment` already asks `TextGenerationService` for exactly the right thing per new parent rank — all four Durrell levels plus diagnostic features ordered conspicuous-to-diagnostic. But `enrichIfNew` calls it only when `externalAuthority.lookup(rankName)` returns a reference, and `ExternalAuthority` is still `EolClient extends EolClientMock`, whose fixture holds four entries — `battus-philenor`, `hippodamia-convergens`, `danaus-plexippus`, `apis-mellifera` — all **species**. `enrichIfNew` is only ever called for order/family/genus, so the lookup misses every time, the model is never called, and every new parent rank is written with `FALLBACK_DESCRIPTION` ("Identified via vision -- description pending."). The gate's intent is real, not accidental: the enrichment system prompt says "Do not invent facts -- only reshape what the source says", so descriptions are meant to be authority-grounded. Two identical placeholder constants exist — `FALLBACK_DESCRIPTION` on the command (the one that fires) and `PLACEHOLDER` on `InsectCatalogIdentificationTransaction` (reachable only when a caller supplies no `parentDescriptions`, i.e. tests).
**Blocking:** No. Identification succeeds; parent ranks are simply catalogued with placeholder text and no features.
**Resolution path:** Three candidates, considered 2026-08-30, none chosen. (a) *Ungate* — call the model for every new parent rank, passing authority content when available and none when not; smallest change, keeps descriptions taxon-level, vision path untouched, but abandons the grounding rule. (b) *Fold into the vision call* — ask the vision agent for the full lineage in one call; fewest model calls, but rank resolution is idempotent and first-writer-wins, so whichever photo first reaches a new order permanently authors that order's description from a single specimen. (c) *Build Phase 4* — the real EOL HTTP client (design: `docs/plans/2026-08-23-eol-client-design.md`), which makes the gate pass as designed but is the largest piece and still falls back for taxa EOL lacks. Whichever wins should also collapse the duplicate placeholder constants.

---

## PL-14 — `MethodObserver.arguments` carries computed state as well as arguments

**Raised:** 2026-10-31.
**Where:** Surfaced on the `accounts-registration-verify` branch while adding decision observations (`withinRate`, `emailUnregistered`, `tokenKnown`, `accountActive`, `delivered`, `badCredentials`, …) to the registration and authentication paths. `MethodObserver` has exactly one constraint-batch entry, `arguments(Consumer<Constraints>)`, so every `isTrue`/`isFalse` decision about the *state of the invocation* goes through it — and `InvariantObservation.emitMetrics` tags only `constraint`, `class`, `method`, `name`, `outcome`, `level`. Nothing on the meter tells "the caller passed bad input" from "the method computed a bad fact about its own run". The engine counts 22 call sites across 7 files (`AccountCommandImpl` 14, `RegistrationTransaction` 2, `NaturalistUserDetailsService` 2, `SmtpEmailSender` 2, `AuthenticationEventObserver` 1, `LoginRateLimitFilter` 1); roughly two thirds are state, not arguments.
**Blocking:** No. Every decision is observed and the `name` tag names it; only the argument/state axis is missing from the tags.
**Resolution path:** Kernel change, own PR. Add a sibling entry `MethodObserver.state(Consumer<Constraints>)` with the same `Class.method.<name>` scope (no metric name changes), carry a `kind` on `InvariantObservation` and emit it as a new tag on `naturalist.invariant.check` (one meter since 2026-11-02, which collapsed `naturalist.observation` + `naturalist.invariant.violation`) — `argument` / `state` / `observable` (the last from `observable`, `namedEntity`, `entityName`). A tag is added, none removed, so existing `tag("name", …)` lookups keep matching. Then re-point the decision sites to `state(...)` and add the rule to `kernels/CLAUDE.md` + ADR-017: *arguments = values the caller passed; state = facts the method computed about its own run.* Rejected name: `decision(...)` — it collides with `observe(Level)` as the terminal verb (`decision(...).observe(...)` reads as two verbs) and excludes non-boolean state.
**Status (2026-11-03, re-point):** On branch `refactor/observer-state-migration` — 91 sites moved to `state(...)`: the 74 `*Dbo.from(...)` mappers (they keep `throwWhenInvalid()` — invalid state that would fail later is stopped by the observer throwing), `RdbmsCatalog.toRef`, `InMemoryCatalog`'s `entity` check, and 15 `MethodObserver` decisions (`AccountCommandImpl` ×5, `NaturalistUserDetailsService` ×2, `RegistrationTransaction` rate check, `AuthenticationEventObserver`, `IdentifyRateLimitFilter`, `LoginRateLimitFilter`, `EmailConfiguration`, `VisionConfiguration`, `SmtpEmailSender.delivered`, `InsectIdentificationCommandImpl` refusal). Left as arguments: `InMemoryCatalog` `contribution`/`provider` (parameter elements), `RegistrationTransaction` email/password, all constructor-dependency checks. Move this entry to `parking-lot-resolved.md` on merge.
**Status (2026-11-03, kernel):** Kernel half done — `Observer.state(String, Consumer)` + `MethodObserver.state(Consumer)`, `ObservationKind` carried on `InvariantObservation` and emitted as `kind=argument|state|observable`; rule in `kernels/CLAUDE.md` + ADR-017. Open: the re-point PR. A 2026-11-03 engine sweep of `Observer.arguments` in main sources adds 78 sites to the 22 `MethodObserver` decision sites above — 74 `*Dbo.from(...)` mappers observing the DBO they just built (a producer's own output, so ADR-017 also asks whether they should `observe` rather than throw), `RdbmsCatalog.toRef` (field-map lookups, already `observe(WARN)`), and 3 in the `InMemoryCatalog` constructor (`entity` from `contribution.searchableEntities()` is state; `contribution`/`provider` are parameter elements, borderline). `TestEntitySource.insertCommon`/`save` were false positives (a final alias of the parameter).

---

## PL-15 — "Username" conflates the login credential with how naturalists refer to each other

**Raised:** 2026-10-31.
**Where:** Since the accounts redesign, authentication is by email: `NaturalistUserDetailsService.loadUserByUsername(String username)` resolves `accountQuery.getByEmail(EmailAddress.of(username).value())`, `NaturalistPrincipal.getUsername()` returns the email, `RegistrationController.autoLogin(String email, …)` calls `loadUserByUsername(email)`, and `domains/naturalists/CLAUDE.md` + `README.md` say "login username = the account `email`". The word *username* now means two things. In Spring Security's `UserDetailsService` contract it is the credential identifier — there it genuinely is the email, and the parameter name is Spring's, not ours. But a naturalist also has a name other people use: the stable `NaturalistName` slug (the cross-domain reference, ADR-001) and the renameable `publicHandle` (slice 3). Those are what naturalists use to refer to each other, what `FieldObservation.observedBy` and the collection lens key on, and what a citation or an attribution should show — and none of them is an email. The design doc's D8 already anticipates a further split (`loginName` = email for adults or a class-scoped username for email-less students), which would make "username" mean a third thing.
**Blocking:** No. Authentication works; the ambiguity is in naming and in the surface we show people. The risk is drift: a template or seam that reads `getUsername()` expecting a handle gets an email, and emails (PII) leak into a page or a reference where a handle belonged.
**Resolution path:** Separate the vocabulary and then audit the seams against it. (1) Settle the three words: **login identifier** (email today; `loginName` once D8 lands — the only thing the `UserDetailsService` contract and the login form see), **`NaturalistName`** (stable slug; references, FKs, URLs), **`publicHandle`** (what people see and type for each other; renameable). (2) Audit every `getUsername()` / `getName()` reader behind the `CurrentNaturalist` seam — `NaturalistHeaderInterceptor`, the templates' current-naturalist view, `AuthenticationEventObserver.targetsAdmin`, `RegistrationController.reDeriveAuthorities` — and make each one read the kind of name it means through `NaturalistPrincipal` accessors (`naturalistName()`, `publicHandle()`, `email()`) rather than the Spring string. (3) Rename the local in `loadUserByUsername` to `loginIdentifier` (the parameter name is Spring's; the body's vocabulary is ours) and fix the `naturalists` docs to say "login identifier", reserving "username" for nothing. (4) Decide whether the login form's field label says *email* (it should, today). Reference twin for the handle/slug split: the naturalists `publicHandle` rename command.

---

## PL-18 — `InvariantObservation` evaluates every constraint twice

**Raised:** 2026-11-14.
**Where:** Surfaced during the observe-every-throw sweep (branch `claude/observe-every-throw-8d0d18`), when Pat asked whether `InsectRankName.of(slug, rank)` can afford an `Observer` call on a hot path (Dbo mapping per row, JSON reconstruction, the entity-ref resolvers). `InvariantObservation.throwWhenInvalid()` calls `violations()`, which runs `isValid()` on every constraint, and then `emitMetrics(...)`, which runs `isValid()` on every constraint again. `observe(Level)` goes through `emitMetrics` too, and `violationNames()` / `violationNamesRemovingPrefix()` each run `violations()` again. On the valid path every check is paid twice. For `InsectRankName.of` that means the kebab regex runs twice. Every `arguments(...)` / `state(...)` call in the repo pays the same.
**Blocking:** No. It hasn't been measured. Each call costs well under a microsecond, against callers that already pay a database round trip or a Jackson parse. The cost is per call, though, and the sweep adds observations to more paths.
**Resolution path:** Kernel change, own slice. Evaluate each constraint once per observation, either at construction or lazily on first use. Keep the result (the violated set, or a held/violated flag per constraint) and have `violations()`, `emitMetrics` and the `violationNames*` methods read that result. Constraints are immutable and their values are captured when the observation is built, so caching the result is safe. Add a test showing a constraint's `isValid()` runs once per `throwWhenInvalid()`. Related but separate: `Observer.forClass(...)` called inline, as in `InsectRankName.of` (an interface can't hold a private `OBSERVER` constant), builds a new `Observer` on every call. A package-private holder class would give it one shared `Observer`.

---

## PL-20 — A phytochemical constituent's identity versus its induction modes

**Raised:** 2026-11-28.
**Where:** Surfaced by the plants observability review (open row 1). `PhytochemicalConstituent` is a `NamedEntity` whose `PhytochemicalConstituentName` (in `domains/identifiers`) is built by `of(plantName, compoundName)`, e.g. `aristolochia-californica-aristolochic-acid-i`. `invariants()` doesn't enforce that rule. The record's Javadoc says a compound made in two induction modes (`InductionMode`: constitutive, induced, developmental) is recorded as two constituents, and those two would need the same name. All 4 rows today are constitutive, so the conflict hasn't been hit. Pat rejected a mode suffix in the name: a scientist names a constituent by its plant and compound, never by its induction mode. A naturalist looks one up by plant and compound, then explores its modes.
**Blocking:** No. The observability row is closed as "parked: domain model". No name rule is added until this is settled.
**Resolution path:** Choose the shape, then enforce the name exactly (as `GlossaryTerm.nameIsSlugOfTerm` does).
1. **Modes inside one record.** The coordinator's recommendation. The name is exactly `plant-compound`. The facts that differ by mode (mode, tissues, roles, notes) become a value-object collection inside the constituent, which means a child table in rdbms and reshaped Dbos, fixtures and tests.
2. **Surrogate identity.** `PhytochemicalConstituent` becomes an `Entity` with a UUIDv7 id. The name becomes a plain field, and a `forPlantAndCompound` query returns the per-mode rows. Under ADR-022 that loses references by name from other domains.

Either way, add `PhytochemicalConstituentQuery.forPlantAndCompound(plant, compound)`. Note that `InductionMode` is in plants-api, so the identifiers module can't build a name from it.

---

## PL-24 — Making the metrics page public

**Raised:** 2026-12-03, building the metrics page ([design](../plans/2026-12-03-console-metrics-page-design.md)).
**Where:** Pat is considering a public metrics page as part of showing the engineering. Since 2026-12-03 the page is `/metrics`, open to any signed-in naturalist (Pat's call: his non-admin account should see it). Self-registration is open, so signed-in is close to public already. Public live counts would expose two things. (1) **Account enumeration:** the account and login classes (`RegistrationController`, `PasswordResetCommand`, `AccountCommandImpl`, `NaturalistUserDetailsService`, …) run `MonitoringMode.ALWAYS` with predicate names like `emailUnregistered`. On a quiet site, someone could submit an email and watch which counter moved, which would undo the uniform answers (e.g. `9012ae0a`). (2) **Visitors' search text** in `naturalist.catalog.search.miss{query}`. No view shows it today.
**Blocking:** No.
**Resolution path:** Decide before production. If the page goes public, add a public route that shows an allowlist of classes and sources (never a blocklist), and keep the explorer's server-built queries. The page never accepts PromQL.

---

## PL-25 — Observability lessons from the araneae failure

**Raised:** 2026-12-04, after the metrics page exposed the araneae `BadSqlGrammarException` (root cause: deployment schema drift since 2026-11-09, found 2026-12-03; the database was repaired 2026-12-04, and `db-init` now refuses a drifted schema, `2842f4bd`).
**Where:** The backstop's `unhandled.<origin>` row found it, but only because Pat browsed to that page. Gaps: (a) nothing pushed the signal; (b) every observation read and write was broken, but the metrics only showed the page that was visited; (c) the metric named the place, not the cause (it looked like a code bug, not the environment); (d) no stack trace or request was reachable from the console; (e) green tests against the standing DB said nothing about the deployment DB.
**Blocking:** No.
**Resolution path:** Pat's pick, best value first (1–3 recommended):
1. **Check every SQL statement at startup:** run each MyBatis select with `LIMIT 0` (or `EXPLAIN`) and refuse to start, naming the statement. This catches drift and SQL bugs where the column check catches only drift. (a, b, e)
2. **Recent-failures panel on `/metrics`:** an in-memory ring of the last ~20 unhandled and caught errors: time, origin, URI template (never the address or user), message, and the top stack frames. First check whether full stack traces are already logged somewhere readable. (d)
3. **Health checks that run on their own:** environment checks under "Health now" (schema matches, image store writable, Prometheus scraping), plus Prometheus alert rules for a new `kind=unhandled` series or a non-zero error rate for 15 minutes. (a)
4. **"New since" marker on the series table:** flag a series first seen inside the window. (a)
5. **A `cause` tag at the backstop** for Spring data-access exceptions (`schema`, `connectivity`, `constraint`, `timeout`), so the metric names the environment. (c)
6. **Settle the J3 existing-code row:** `Observer.countError` / `InvariantObservation.emitMetrics` swallow a failed metric write uncounted, so if Micrometer breaks, the page goes dark without telling anyone.
7. **Tag `status404` with the URI template** (low cardinality) so 404s say which route.

---

## Conventions

- New entries get the next `PL-N` ID; numbers are never reused.
- Resolving an entry means the answer landed in code or in a strategy doc (identification.md, structural-commitments.md, an ADR). Move the entry to [`parking-lot-resolved.md`](parking-lot-resolved.md) with a `**Resolved:**` line; the live file stays scannable, grep still finds the history.
- Don't ripple to other docs when raising an entry. The parking lot is the one place a fork lands. Strategy docs only update when the question is *resolved*.
