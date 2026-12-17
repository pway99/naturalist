# Observability standards

**Status:** in use since 2026-11-15; linked from `CLAUDE.md`. Decision history:
[`notes/observability-decisions.md`](notes/observability-decisions.md) (not part of the rubric).

This document says how naturalist code observes, and why. It is the rubric the code reviewer
applies. [ADR-017](adr/ADR-017-observability-monitoring-and-validation.md) keeps the mechanics:
the `naturalist.invariant.check` meter and its tags, the constraint graph walk, and
`MonitoringMode`. Where this document and older guidance disagree, this document wins.

## Why we observe

The app is resilient:

- A user never sees a 500.
- Invalid input is rejected with a clear refusal.
- The maintainer never reads or monitors logs.

Observation keeps the third promise without breaking the first two. Everything the maintainer
needs to know reaches them as a count on `naturalist.invariant.check`, under a name a reviewer
can open, and alerts fire on those counts. Something that is not counted, the maintainer never
learns about. **The critical rule is that every exception is noticed.**

One meter carries product signal instead of health, and nothing alerts on it:
`naturalist.catalog.search.miss` (Prometheus `naturalist_catalog_search_miss_total`), a catalog search that found nothing, tagged with its query.
The query is visitor text, so `SearchMisses` (kernel `catalog`) bounds the tag: a query not
shaped like a name is `__unshaped__`, and after 256 distinct values a new one is `__overflow__`
(PL-22). A new meter of this kind needs the same bounds before it tags anything a visitor typed.

One family of meters carries the state of an outside source instead of our own health: the EOL
release watch (`ReleaseWatch`, `EolReleaseMetrics`) publishes `eol.hierarchy.release.check` (counter,
tagged `outcome` `ok` / `failed`), and the gauges `eol.hierarchy.release.newer` (1 when EOL has
published a higher version than the live one), `eol.hierarchy.release.upload` (1 when it has published
another upload of the same or a lower version), `eol.hierarchy.release.last_success` (epoch seconds
of the last successful check) and `eol.hierarchy.release.live` (1, tagged with the live `version` and
`zenodo_record`). A failed check is also noticed (`noticeError`, J3); these meters say what EOL has
published, so an alert on them asks for an import, not a fix (Pat, 2026-12-10).

A count is only useful if it says what happened and where. So the point that observes is the
point that knows the context: the operation that was running, what it needed, and whether it
could carry on. That is why the consumer observes rather than the producer, and why a type that
carries values never throws on construction. An exception from a DTO constructor or
`Enum.valueOf` knows only its own value. It cannot say which operation failed or whether the value
mattered, and without logs nobody can work that out.

Observation is also how the code keeps learning. Every object's state is observed as it moves
through the system, so a change that breaks an invariant nobody expected shows up as a count
during a rolling deployment, not in a manual QA cycle or a user's report. That is why guards stay
(J5) and why a value is observed again by each consumer (P2): together they are the confidence a
refactor needs.

## Levels

The `level` tag says who has to act. `Level`'s Javadoc carries the same rules.

| Level | Means | Who sets it |
|---|---|---|
| `ERROR` | An exception was thrown: `throwWhenInvalid()`, or `noticeError`. A business rule saying no is one (J2): throwing takes over the caller's control flow, so the refusal counts at `ERROR`, never `WARN`. A wiring defect is one too: the application was assembled wrong (a call reaching an unwired default such as `NoOpVisionService`, a lookup of a resilience strategy the composition root never registered), so the code refuses through `throwWhenInvalid()`, or `throwWhenInvalid(() -> refusal)` to keep its own exception type. | The framework only. A call site never passes `ERROR` to `observe(...)`; a count with no throw is a contradiction. The one throw counted below `ERROR` is `throwWhenInvalid(level, refusal)`, at an edge whose framework takes its answer as an exception (M1). |
| `WARN` | Something is wrong and the code carries on: invalid data left out, broken logic, a value our own code produced that fails its invariants, a refusal answered without throwing. The maintainer triages. | The call site, with `observe(Level.WARN)`. |
| `INFO` | Signal, not a problem: what callers ask for that we lack (B1), a restricted path in use (J5). No action needed. | The call site, with `observe(Level.INFO)`. |

A refusal answered without throwing is `WARN` only when something on our side is wrong. When the refusal
is about outside data that is fine as it is, and nobody has to act, it is `INFO`: an ambiguous name
(`EolTaxonQueryImpl.pageFor` answers a homonym such as Morus with no page, `refused("nameUnambiguous")`)
says what the data cannot settle, not a defect. Pat, 2026-12-12.

A value an edge has already checked is no longer outside data once it moves inward. The edge counts a
malformed request at `INFO` (B1); a component behind it that refuses the same value, already
shape-checked, has been handed a bad value by our own code, and counts that refusal at `WARN`. The
relationship-graph providers (`InsectsRelations.resolve`, `PlantsRelations.resolve`,
`ChemistryRelations.resolve`) check the slug the edges (`GraphController.graph`, `HomeController.home`)
already shape-checked through `GraphFocus`, so their `kebabFormat` and `entityName` refusals are `WARN`.
Pat, 2026-12-13.

A caller observes what it passes on, even when the callee also checks it, so the error surfaces where it
starts: a rank page that hands the signed-in naturalist's name to the journal checks that name itself and
throws when it is invalid (`throwWhenInvalid()`), so a defect in the page points at the page, and a new rank
page that forgets to observe before requesting fails at once. The callee still checks as the backstop for a
caller that forgets. Double counting is accepted. Pat, 2026-12-15.

## Principles

- **P1. Resilient by default.** No 500s, and the maintainer never needs a log. Every rule below
  serves this.
- **P2. Every exception is noticed at the point that knows what failed and why.** Observe
  wherever a value or failure is consumed, however often it was observed upstream: each layer's
  observation names its own layer, and the metrics are read together. The one limit is inside a
  single handler: a `catch` notices its exception once (M15). Judge each handler on its own;
  never trace the call path to decide whether a layer may observe. Example: a failed insert is
  noticed in `InsectLifeStageTransaction.insert` and again in `AbstractEntityRepository.insert`;
  metrics are tagged by class and method, so the two counts stay apart.
  **Exception: a value read from a cache.** A value answered by `SnapshotCache.get()` is not
  observed again by its reader. The cache checks every value's invariants when it is built (and
  `empty` when it starts), refuses one that breaks them, and holds only immutable types, so the
  value is as valid as when it was checked. A cache exists for hot read paths, and observing on
  every read redoes a walk that only a rebuild can change. Example: `TreeOfLifeQueryImpl` answers
  from `tree.get()` without observing the `CladeForest`; `SnapshotCache.rebuild` counts a refused
  forest under `TreeOfLifeQueryImpl.rebuild.candidate` (Pat, 2026-12-16).
- **P3. Bad input from outside is rejected at the edge.** An edge is an inbound adapter: a
  `@RestController` or a message handler. Jackson deserializes the request there, before anything
  is submitted to a core module, so an inbound deserialization error never reaches domain or
  kernel code. The edge turns it into a refusal and notices it.
- **P4. A business rule saying no is a decision.** It is observed under a predicate name at
  `WARN`, before the exception the operation throws.
- **P5. A caught failure is noticed with how it was handled,** using
  `noticeError(name, e, Handling.X)`.
- **P6. Producers hand values on and consumers decide.** Types that carry values (DTOs, records
  read from storage or JSON, enums mapped from strings) hold what they were given and declare
  `invariants()`. A lookup from a string returns null for a value it does not recognise. The
  consumer observes and
  either carries on, when the invalid part is not involved, or throws.
- **P7. Each edge has a backstop.** A last-resort handler at every web and bus edge notices every
  exception that reaches it and returns a defined response. Each time the backstop fires, no
  handler mapped the failure to a response, and that is a defect to fix at the source.
- **P8. Production teaches.** Observe state as it moves, so an unexpected invariant break is
  counted during a rolling deployment instead of waiting for manual QA.

## How these standards are enforced

If every rule were mechanical, one OpenRewrite recipe would do. Observability needs judgment.
Whether something is a decision, whether a consumer can carry on, and which name explains a
failure are questions a pattern match cannot answer. Enforcement is therefore split into three
kinds, and each rule below is tagged with its kind.

| Kind | Who checks | When |
|---|---|---|
| **Tool** | OpenRewrite recipe or ArchUnit rule | Build. A reviewer does not spend time on these once the tool exists. Until it exists, the reviewer checks it. |
| **Judgment** | The code reviewer (a skill or a configured review agent) | Every change. The reviewer applies the rule's *test* and cites the rule ID with a file and line. |
| **Backstop** | Production (P7) | Runtime. A backstop count is an alert and a defect. |

**The reviewer.** The aim is for the maintainer to review findings, not code. The reviewer:

- reads this document as its rubric and nothing else as authority;
- applies the judgment rules, and the tool rules whose tool does not exist yet, to every changed
  method in full (old lines included) and to callers whose flow the change alters;
- reports each finding as rule ID, file:line, what it saw, and the fix the rule implies;
- marks a finding *uncertain* when the rule's test does not settle it, so the maintainer looks at
  that one;
- sorts its findings into two sections: *this change* (lines the change added or edited, and
  rules the change broke elsewhere), which the author fixes, and *existing code* (old lines in
  changed methods, class-level rules on untouched lines, anything met while following a call),
  which goes to the maintainer and is never fixed in the same change, so a small change stays a
  small diff;
- never edits code, this document, or the tools.

The author (human or agent) applies the same tests while writing. Each test is worded so that
the author and the reviewer reach the same answer.

The reviewer is the read-only `observability-reviewer` project agent
(`.claude/agents/observability-reviewer.md`). The session that wrote a change dispatches it
before declaring the task done; Pat runs it with `/observability-review [PR# | branch | path]`.

### The reviewer uses the Kaname Engine

Most judgment rules depend on code outside the diff: who calls a changed method, who catches what
it throws, and what a consumer does with what it receives. The reviewer answers those questions
with the Kaname Engine, not grep or whole-file reads. The engine works from resolved symbols, so it
does not confuse same-named methods and does not match comments.

| Rule | Engine question | Tool |
|---|---|---|
| J1, J3, P2 | Who calls this method, and does each call site catch or propagate its failure? How does each handler exit? | `java_failure_handling_census` with `ownerFqn` + `methodName` |
| J1 | Which handlers anywhere would catch this exception type, and does each notice or hand it on? | `java_failure_handling_census` with `exceptionFqn` |
| J3 | Does the `Handling` match the exit? | the census's handler exit: `RETHROWS_CAUGHT` → `RETHROWN`, `THROWS_OTHER` → `WRAPPED`, `RETURNS` / `FALLS_THROUGH` / `LEAVES_LOOP` → `SWALLOWED` |
| J2 | Where is this domain exception thrown? | `jvm_find_type` on the exception, `siteKind: body` |
| J4 | Who consumes this producer's value, and which parts do they use? | `jvm_find_method` for callers, then `java_class_source` with `member` |
| J5 | What does this type declare as valid? | `java_class_source` with `member: invariants` |
| J7 | Which non-private methods in the diff's units take parameters, and does each open with an `arguments(...)` check? | `java_file_outline` for the signatures, then `java_class_source` with `member` |
| C1 | Where are project enums mapped with `valueOf`? | `jvm_find_method` with `methodName: valueOf` |
| M5, M6, M7 | Any `Objects.requireNonNull`, logger, or `io.micrometer` use in the diff's units? | `jvm_find_method` / `jvm_find_type` on those owners |

The census shows where a failure is handled, how the handler exits, and (since engine rc11) every
call the handler makes. Pass `callTarget: "com.naturalist.observability.Observer#noticeError"` (or
`...MethodObserver#noticeError`) to list each handler's calls with their constant arguments: the
notice's name and its `Handling` constant sit beside the handler's `exit`, so J3 is read straight off
the answer. A target the handlers never call is refused with the targets they do call
(`candidates`), which is itself the answer "no handler here notices". The reviewer reads a handler
with `java_class_source` only when the census cannot see the call: a notice inside a lambda or a
nested class, a name held in a local, or a constraint (`state(...)`) rather than `noticeError`. The
census also reports the log level a handler uses, which flags M6.
Each tool's blind spots are in its `cannotSee` field. A finding that rests on one of them is marked
*uncertain*.

## Rules

Each rule has a statement, a **test**, real examples from the repo, and its kind. Examples are
shown with the standard variable names (M13).

The rules hold for every class under `src/main`, test-support code included: `framework-test`,
the `*-repository-test` mocks and seed DTOs, and the `*-test-context` facades and doubles. Code
under `src/test` is out of scope. Decided 2026-11-27.

**Only the runtime code path is counted** (Pat, 2026-12-04). Count exceptions only on the code path the
running application serves from; leave out startup and test-only code. A failure there stops the start, the
run or the test in front of whoever began it, and no metrics collector (Actuator, Prometheus) is running to
record a count anyway. So no rule asks such code to count what it throws, or to observe its parameters only so
that a throw would be counted: J1 and J7 both stand aside there, and the code still throws at once and never
swallows a failure. It covers:

- startup: composition roots, startup validation and the one-shot tools run before the app starts
  (`apps/test-db-seeder`, its `DeploymentDbInitializer` that runs as `db-init`, and the `*RdbmsSeed` classes);
- the operator tools run by hand: `apps/eol-importer` (Pat, 2026-12-08). It runs against a live deployment
  while the app reads, but no metrics collector runs in its process, and the operator watches its report and
  exit code, which name every refusal and failure;
- test-only code: `kernels/framework-test`, `kernels/persistence-test` and JUnit tests wherever they live.

The `*-repository-test` mocks and the `*-test-context` doubles are not test-only in this sense: they stand in
for production adapters and run in the app under the `mock-data` profile, so they keep the full rules, as below.

One narrowing for `kernels/framework-test` (Pat, 2026-11-28): it never runs in production, so its
counts reach no dashboard. It **throws** on an invalid configuration or operation, so the developer
or agent running the test sees it at once, and it never swallows a failure; counting before the
throw (an observation, a `noticeError`) is optional there. The `*-repository-test` mocks and the
`*-test-context` doubles stand in for production adapters and keep the full rules.

The same narrowing covers code that runs only in development mode and never in the packaged jar:
`JteConfiguration`'s dev-mode template resolver (`gg.jte.development-mode`, used by
`spring-boot:run` and tests) throws `TemplateNotFoundException` without counting it (Pat, 2026-11-29).

Build-time tooling is exempt (Pat, 2026-11-29). The OpenRewrite recipes in
`tooling/naturalist-rewrite` run inside Maven while the build checks the code; they never run in
the application, so their counts would reach no dashboard, and a failure stops the build in front
of whoever ran it. They are not held to these rules, and the reviewer skips them on purpose.

JUnit test classes are out of scope wherever they live, the contract-test interfaces
(`*EntityRepositoryTest`) in a `-repository-test/src/main` included, default methods and all: a
test throws to fail, and nobody monitors metrics from unit or integration tests. Test doubles,
mocks and test contexts stay in. Pat, 2026-11-28.

A test that asserts a metric is the exception, not the rule: assert a count only when the count is
the behaviour under test and nothing else the code does shows it (a refusal or a swallowed failure
with no other effect). Prefer asserting what the caller sees: the return value, the exception, what
was stored. A test that does count asserts the Observer's counts, not Micrometer meters, through
`ObserverCounts` (`framework-test`, `com.naturalist.test.observability`): a test that registers
`NaturalistTestExtension` reads `nte.counts()`; any other registers
`@RegisterExtension final ObserverCounts counts = ObserverCounts.create();` as a field at the top of the
class. Querying is `ObserverCounts`' job, not a helper's: `counts.violations("Class.method.label")`,
`violationsUnder`, `checks`, `held`. Counts hold only what the test's own thread counted, so tests never
see each other's, in order or in parallel; a count made on another thread (a real server's request
thread) needs `counts.bind()` there too. No test attaches a registry to `Metrics.globalRegistry`,
which every test in the JVM shares (PL-26), and main code carries nothing for tests. One exception: `kernels/framework`'s own tests
cannot reach `framework-test` (it depends on `framework`), so its few metric tests attach a
`SimpleMeterRegistry` to the global as before. That is safe only because surefire gives each module a
JVM of its own and no test runs in parallel; if `framework` ever turns parallel execution on, those
classes run `@Execution(SAME_THREAD)`. The reviewer never reports a missing metric test. Pat, 2026-12-04.

### Judgment rules

These rules are where review time goes.

#### J1. Every throw is noticed

**Kind:** Judgment. A recipe can flag candidates (a `throw`, `orElseThrow()` or empty `catch`
with no observation in the same method) but cannot decide them.

**Startup assembly is exempt.** Code that runs only while the application is being wired
(composition roots, `*Assembly.from` factories, registry validation at startup) fails the
deploy if it throws. That failure cannot reach a user as a 500 and cannot go unseen, so J1 does
not ask it to notice exceptions it lets through. A one-shot tool run by hand, such as
`apps/test-db-seeder` and the `*RdbmsSeed` classes it calls, is exempt for the same reason: a
failure stops the run with a stack trace in front of whoever started it (Pat, 2026-11-28).
A `@ConfigurationProperties` record whose compact constructor refuses a blank or unknown value
(`VisionProperties`, `AdminProperties`) is startup assembly too: the throw fails the boot. The
exemption covers a throw that stops startup, never a failure startup code catches and carries on
past: that is noticed like any other (`ResilienceNameValidator.beanType`,
`noticeError("getType", e, Handling.SWALLOWED)`; Pat, 2026-11-29).

Every exception that leaves or is swallowed by our code is noticed (P2). That happens in
one of three ways:

| The exception is… | Noticed by |
|---|---|
| a refusal of caller input | an `arguments(...).throwWhenInvalid()` constraint (J-rules below, M1) |
| a refusal by a business rule | a decision constraint ending in `throwWhenInvalid()` (J2) |
| a failure our code caught | `noticeError(name, e, Handling.X)` (J3) |
| a failure nobody caught | the edge backstop (P7), which counts it as a defect |

**Test.** For each `throw`, `orElseThrow()`, `catch` and call that can fail: *if this happens a
thousand times tonight, which count goes up, and does its name say what happened?* If no count
goes up, it is a finding.

Right: a caught failure is noticed, then wrapped with its cause.

```java
// FileSecretProvider.lookup
} catch (IOException e) {
    methodObserver.noticeError("fileRead", e, Handling.WRAPPED);
    throw new IllegalStateException("secret file could not be read: " + path, e);
}
```

Wrong: a refusal of caller input that nothing counts.

```java
// PlantsEntityRefResolver.resolve
if (!PLANTS.value().equals(domain)) {
    throw new IllegalArgumentException("Unknown citation subject domain: " + domain);
}
```

The fix is an `arguments(...)` constraint on `domain` (`isTrue(PLANTS.value().equals(domain),
"isPlantsDomain")`) followed by `throwWhenInvalid()`.

#### J2. A refusal is thrown at ERROR, naming every rule it broke

**Kind:** Judgment.

When an operation refuses because a business rule says no, it checks the rule with a predicate-named
`state(...)` and ends the check in `throwWhenInvalid()`. A refusal is the restrictive side of
observability: the operation (a write, most often) does not happen, and the throw takes over the
caller's control flow, so it counts at `ERROR` like every other throw (Levels). Never end the check in
`observe(Level.WARN)` and then throw by hand.

Check every rule the operation applies in one chain, so that all of them are evaluated before the
throw. The `InvariantViolationException` it throws then carries every invariant the request broke,
not only the first, and the caller can show the user which rules their action broke: the user
started the action, so they can review why it was refused. A branch that neither refuses nor fails
is not a decision under this rule. Pat, 2026-12-08: "this is a persistent operation, its the
restrictive side of observability. throwing with a WARN is odd, its a legitimate ERROR."

A refusal that must keep its own exception type (an edge's framework, or a wiring defect) uses
`throwWhenInvalid(() -> refusal)`. A wiring defect, where the application was assembled wrong (an
unwired default reached, a strategy looked up that nobody registered), refuses the same way:

```java
// Resilience4jResilience.retry
Retry r = retries.get(name);
observer.state("retry", i -> i.notNull(r, "configured"))
        .throwWhenInvalid(() -> new UnconfiguredResilienceException("retry", name));
```

A cache name claimed by a second class is a wiring defect too, and refuses at startup through
`throwWhenInvalid()` (`CacheMeters.gauge`, `nameUnique`); the same class building its cache again under
its own name is allowed. Pat, 2026-12-13: two classes sharing a name would share one Redis key space once
`KeyedCache` has a Redis adapter, so one reads the other's values (a deserialization error, or silently
the wrong value).

A refusal whose exception is a subtype of `InvariantViolationException` (so the caller can tell it apart
and still read every rule it broke) is built from the observation's scope and violations with
`throwWhenInvalid(BiFunction)`, usually the subtype's constructor (Pat, 2026-12-10):

```java
// EcologySightingCommandImpl.correctIdentified
methodObserver.state(s -> s
        .isTrue(stored.identification() == null, "notYetIdentified"))
        .throwWhenInvalid(AlreadyIdentifiedException::new);
```

"Every rule" means every distinct rule, not one rule repeated per child row. A check run inside a
loop over child rows (one `compoundFound` per compound a product lists, in
`ProductTransaction.insertChildren`) may refuse on the first row that breaks it; it need not collect
every failing row before the throw (Pat, 2026-12-10: "it can fail on the first thats fine").

A refusal expected under load stays at `ERROR` too: a budget or rate refusal (`withinBudget`,
`withinRate`, `withinClientRate`) and a user's photo that does not decode (`decodable`). `ERROR` is what
alerts are built on, and a rise in these is worth an alert of its own (more users, or someone probing).
The catch-all alert leaves them out by the `name` tag, narrowed by `class` and `method` where a name is
shared, and each is alerted on with its own threshold (Pat, 2026-12-10). Never lower such a refusal to
`WARN` to keep it out of the error alert.

A user's photo is decoded once, in the image store, never at the edge: a decoded raster is tens of MB
of heap, and holding one from the edge to the store under load costs more than knowing earlier. So the
store, not the edge, finds a photo that does not decode; it counts `decodable` once, at `ERROR`, and
throws `ImageRefusedException` (Pat, 2026-12-10: "Error"). An edge answers every refusal of a client's
image with `422 Unprocessable Content` rather than a redirect, so the `http.server.requests` `uri` and
`status` tags show which edge a bad image came through (Pat, 2026-12-10).

Pat, 2026-11-29.

**Test.** *Does this branch end in a refusal the caller will see? If yes, is it a `state(...)`
whose names say the reasons, ending in `throwWhenInvalid()`, with every rule checked before it
throws?*

Right:

```java
// CladeSaveTransaction.doExecute: all four rules are evaluated, and the exception names each one broken
observer().state("doExecute", s -> s
        .isFalse(neighbours.sharesBookmarkWith(info), "uniqueBookmark")
        .isTrue(neighbours.nestsOrStaysApartFrom(info), "nestedOrDisjoint")
        .isFalse(neighbours.duplicatesPlacementOf(info), "distinctPlacement")
        .isTrue(known.containsAll(citations), "referencesKnown"))
        .throwWhenInvalid();
```

Wrong (the form before 2026-12-08, still in existing code; see Known gaps):

```java
// AccountCommandImpl.register
InvariantObservation decision = methodObserver
        .state(i -> i.isTrue(existing.isEmpty(), "emailUnregistered"))
        .observe(Level.WARN);
if (!decision.violations().isEmpty()) {
    throw new DuplicateEmailException("email already registered");
}
```

**The decider observes.** The method that applies the rule observes it, even when a caller
catches the refusal and translates it, so every future caller is covered. A caller that
translates the refusal may observe it too (P2), and may reuse the decider's constraint name: the
metric name is `Class.method.constraint`, so the two counts stay apart, and together they give an
aggregate (the decider's) and a per-caller count. An alert on the decision keys on the decider's
full name (`name="UsageCommandImpl.reserve.withinBudget"`), never on the bare constraint
(`name=~".*\\.withinBudget"`), so it fires once per refusal. Pat, 2026-11-28.

Wrong: `UsageCommandImpl.reserve` throws `BudgetExceededException` when
`cu.used() >= rule.limit()` and observes nothing. Today only its caller,
`IdentificationCommandImpl`, counts `identify.withinBudget`, so a new caller would refuse
without anything being counted.

#### J3. A caught failure is noticed, with the matching handling

**Kind:** Judgment. A tool can check that a `catch` contains `noticeError`; whether the
`Handling` and name are right needs a reader.

Every `catch` that handles a failure calls `noticeError(name, e, Handling.X)`, with the `Handling`
matching the catch's next statement:

- `SWALLOWED`: it returns a fallback, skips the step, or does nothing;
- `RETHROWN`: it throws `e` itself, after any cleanup;
- `WRAPPED`: it throws a new exception with `e` as the cause.

The name is the call that failed: the kind of call, then what it does (`sqlInsert`, `sqlUpdate`,
`fileWrite`, `httpPost`, `jsonSerialize`). Never a past-tense result such as `inserted`: on a
dashboard it reads as a count of successes. When one handler covers two calls of the same kind,
add what each one touches (`sqlInsertParent`). Every path through one catch uses the same name.
The `NoticeNameNamesTheCall` recipe (in `EnforceArchitecture`) marks a name literal ending in
`-ed` or `-able`, or an irregular past tense such as `found` or `read` (2026-11-29).

A failure the catch turns into a decision it answers without throwing (a `WARN` refusal, an `INFO`
signal) is recorded as one instead: `methodObserver.refused("notBusy").observe(Level.WARN)`. A
decision that throws ends in `throwWhenInvalid()` (J2). Never record a caught failure
with `refused` at `ERROR`: that is what `noticeError` is for.

**Test.** *Read the catch's last statement. Does the `Handling` describe it?*

Right:

```java
// IdentificationCommandImpl.storeReserveAndIdentify
} catch (RuntimeException e) {
    observer.noticeError("storeReserveAndIdentify", "decide", e, Handling.RETHROWN);
    try {
        imageStore.delete(STAGING_SPACE, staged);
    } catch (RuntimeException deleteFailure) {
        observer.noticeError("storeReserveAndIdentify", "fileDelete", deleteFailure,
                Handling.SWALLOWED);
        e.addSuppressed(deleteFailure);
    }
    throw e;
}
```

**A failed cleanup is counted.** Attaching it with `addSuppressed` is not noticing it. A delete
that fails leaves its file behind; failed deletes accumulate until the disk is full, and then
the whole system stops. The cleanup's catch notices the failure (`SWALLOWED`: the original
failure is what propagates).

**A reply to our own call.** When code parses the reply to a call *we* made (a model's tool
output, a vendor's response), a parse failure means a dependency misbehaved, not that the user
sent bad input. The code that parses the reply notices it here, with `WRAPPED` or `SWALLOWED` by
its exit, and never as a refusal. This is not B2: B2 covers only inbound requests at an edge.

#### J4. The consumer chooses throw or observe

**Kind:** Judgment.

A method that receives or acquires a value chooses the terminal operation by asking *would the
invalid value make this method throw?*

- **Yes:** `throwWhenInvalid()`, so the exception is counted under a name. Example:
  `InsectLifeStageDbo.toEntity` checks `isStageKind(stageKind)` before switching on it, because an
  unknown kind reaches the `default -> throw`.
- **No, or it is someone else's call:** hand it on. A method whose own decision depends on the
  value observes it (`observe(level)`); one that only passes it on observes nothing of it, because
  the consumer that uses it observes it. Example: a repository read checks its arguments and
  returns what it read without observing it; the query or command that uses the result observes
  it.
- **A value read from a `SnapshotCache`:** neither. The cache refused any invalid value before
  it could be read, so the reader trusts it (P2's cache exception, Pat 2026-12-16).

A producer never throws on a value only because it is invalid; it does not know whether its
consumers care. **Observe what you were given, not what you built.** A method's `arguments(...)`
check covers its input; it does not then re-check the value it built from that input with a
throwing `state(...)`, because that takes the decision away from the consumer that receives it.
Example: `*Dbo.from(entity)` observes `entity` as its argument and returns the Dbo, with no
`observable(dbo)` check after building it.

**A Dbo's mapping to the entity is a read, and is permissive.** `toEntity` and the child Dbos'
`to*` methods throw on nothing they read: an unrecognised column maps to null (C1), a name is
built as stored, and the consumer observes the result. Their arguments are checked only for
presence (`notNull`, `throwWhenInvalid()`), since a missing collection would throw here; what the
collections hold is handed on unchecked. Each one observes its own row at `WARN` first
(`state(s -> s.observable(this, "row")).observe(Level.WARN)`), so a stored value the code no longer
recognises, such as a renamed enum constant, is counted under the Dbo, the method and the column
(`InsectLifeStageDbo.toEntity.row.habitatMoisture`). The repository contract tests guard the
mapping; only this observation sees bad data already stored. The one exception is a value with no entity to build at all, such as an unknown
`stageKind` with no permit to switch to (the example above). Example:
`InsectLifeStageDbo.toEntity`.

**Test.** *Which parts of the value does this method use? Would an invalid one throw here?*

**A read whose answer is undefined on corrupt stored structure throws.** A read assembles its
answer from several stored rows, such as a lineage walked up through parents. If those rows break
a rule the writer guarantees, such as a parent cycle the importer rejects before promote, there is
no correct answer to hand on. A cut-off result would be silently wrong. So the read checks the
structure it walked with `state(...)` and `throwWhenInvalid()` at `ERROR`, rather than handing on a
partial result. The corruption is our own defect, not a value for a consumer to judge. This is not
a licence to re-check a single row the read only passes on; that row is still handed on (above).
Example: `EolTaxonRepositoryMock.lineageOf` (`lineageWithinLimit`), and the rdbms lineage query
beside it (Pat, 2026-12-08).

**A foreign-key extractor hands on.** The function a `TestEntitySource`'s `ForeignKeyConstraint` uses to
read a key from a record answers null when the record's own value is null or malformed, rather than
throwing while it builds a key from it. A null key passes the constraint, and the record's `invariants()`
report the bad value under the record. This applies only to a malformed value inside the record; the
store's constraints stay as strict as they are. Example: `EolTraitTestEntitySource.predicateTerm`
(Pat, 2026-12-09).

**A cached deterministic failure is counted once, where it happens.** A builder that catches a
failure which would recur identically on every retry (the same input always fails the same way)
may cache the empty answer. It notices the failure once, in its catch (J3), and its callers
read the empty answer without observing it again. A caller's "not available" answer, such as a
404, is then not a second count: it measures only how often the result was asked for, not a
new failure. This applies only when the input is fixed and the failure deterministic; a
failure that could pass on retry is not cached and is counted every time. Example:
`DepictionRenderer.renderMolfile` (`molfileBuild3d`), read by `ChemistryController.structure`
and `compoundPage` (Pat, 2026-12-13).

**A command leaves out a stored row it only carries along.** A command that reads stored rows to
adjust them as a side part of its change (pruning a corrected sighting's photo tags) filters them with
`methodObserver.validState(Level.WARN, ...)`: an invalid row is counted and left as it is, and the change
the naturalist asked for still goes through. Refusing would block the naturalist's edit over a row they
cannot see or fix. Example: `EcologySightingCommandImpl.correct` (`photo`) (Pat, 2026-12-14).

**A name built from an authority's canonical name is observed before it is read.** An identification
receiver that builds a catalogue name (`InsectGenusName.of(slugOf(canonicalName))` and the like) from
EOL's canonical name checks it with `methodObserver.state(s -> s.entityName(name, "pageName"))
.throwWhenInvalid()` before the first `getByName` or write that takes it. A name EOL spells in a way the
catalogue cannot (a hybrid sign, a subgenus in parentheses, an accented letter) would make the read
throw anyway, so it is refused here, counted under the receiver and the page rather than under the
query. This applies to every place a receiver builds such a name, on the vision path and the correction
path alike. Example: `InsectIdentificationReceiver.catalogued` (Pat, 2026-12-17).

**A command observes what it builds before handing it on.** An aggregate, entity or value a
command instantiates is observed with its kind's constraint (`aggregate(...)`, `valueObject(...)`,
`observable(...)`, M14) and `throwWhenInvalid()` before it is passed to a transaction, so an
invalid one is refused with a count instead of failing inside the transaction. Place the check
so that anything the command already did (a stored file, a reservation) is undone when it
refuses: inside the `try` that cleans up, or before the side effect. Pass the instance you
observed, not a new one.

#### J5. `invariants()` state the type's real rules

**Kind:** Judgment.

`invariants()` declares what makes an instance valid in the domain, including cross-field rules
(`isTrue(family.belongsToOrder(order), "familyBelongsToOrder")`), not just null checks. A
consumer can only decide (J4) about rules the type declares.

When a change adds a rule about an entity's field (a command now limits `notes` to 2000
characters), the entity's own `invariants()` must declare it too, even though the entity is not
in the diff (`whenNotNull(notes, c -> c.maxLength(notes, MAX_NOTES_LENGTH, "notes"))` on
`OrganismObservation`). The limit lives with the entity, and the command uses the same constant.

**Test.** *Name a value of this type the domain would call wrong. Does `invariants()` reject it?*

A plain result record handed back to startup or tooling code (a tally such as
`FilesystemImageStore.ConformReport`, returned to the seeder) is not a framework kind and needs no
`invariants()`. Pat, 2026-11-17.

The same goes for any constraint, inside `invariants()` or not: **a constraint that can never fail
by construction is a finding.** It checks something the same code already guarantees (a record's
`toString()`, a value built on the previous line, a value already guaranteed by an earlier check in
the same method), so it looks like an observation but counts nothing. Example:
`isTrue(!stored.toString().isBlank(), "storedNamed")` is never false, because a record's
`toString()` is `FileName[value=…]`; observe `valueObject(stored, "stored")` or `stored.isValid()`.

**A guard is not a finding.** A constraint that cannot fail only because of how *other* code
behaves today is a guard: a producer's unwritten contract, or a cross-field rule the factory
happens to satisfy. It is what catches the refactor that breaks the contract, and removing it
lowers the confidence a refactor needs. Keep it, and name the contract it guards. Example: a rank
page's `isTrue(plant, Plant::hasSpecies, "hasSpecies")` cannot fail while `PlantFactory.buildByName`
always sets the asked-for rung, but a query that degrades to the genus would trip it. It would not
render a species page with no species. The test: *does it fail only if code elsewhere changes?* Then
it is a guard. Pat, 2026-11-26.

**Exception: a restricted path announces itself.** Under `MonitoringMode.ALWAYS`, a constraint
placed inside the branch it names counts every entry to that branch. That is a deliberate
non-error signal, and it is not a finding when the branch is a restricted code path the maintainer
must know is being used. Example: in `NaturalistUserDetailsService.loadUserByUsername`,
`state(i -> i.isTrue(isConfigAdmin, "isConfigAdmin")).observe(Level.INFO)` inside
`if (isConfigAdmin)` counts every config-admin login. The constraint is named after the branch
condition. The exception never covers an `ON_FAILURE` observer, where the constraint counts
nothing.

#### J6. Names say the reason

**Kind:** Judgment, partly tool-checkable.

A constraint's name becomes the metric tag and the alert, so it has to explain itself:

- a parameter check is named after the parameter (`"email"`);
- a decision or cross-field rule is named after the predicate method it calls, so a reviewer can
  open it (`isFalse(token.isConsumed(), "isConsumed")`), or after the condition that must hold
  (`"emailUnregistered"`, `"withinBudget"`);
- a caught failure is named after the call that failed (`"fileRead"`, `"sqlInsert"`).

**Test.** *Read only the tag `Class.method.name`. Can you say what happened without opening the
code?*

#### J7. A callable method observes its parameters

**Kind:** Judgment, partly tool-checkable.

A method another class can call (public, protected or package-private, static or not) checks
every parameter it uses before using it: `arguments(...)` with the kind's constraint (M14:
`identifier`, `entityName`, `readModel`, `notNull` for a plain reference, ...), ending in
`throwWhenInvalid()` (M1) or, at an edge that answers instead of throwing, in `observe(...)` (B1).
Without the check, a `null` throws an NPE nobody counts (J1), and an invalid value produces a
silently wrong result. That every caller checks the value today does not exempt a non-private
method: a caller added later may not, and observation is cheap (Pat, 2026-12-17, on
`GraphView.nodeOf`'s `summary`). A private helper may rely on its caller's check, when every caller checks the
value it passes. So may a protected hook whose only caller is a method of its abstract base that
checks those arguments first (`AbstractEntityRepository.getByName` checks `identifier(name, …)`
before calling `doGetByName`). The base method is `final` where it can be; where a proxy must
override it, it cannot be (`Transaction.execute` is `@Transactional` and CGLIB overrides it; so is
framework-test `TestEntitySource.save`), and an enforcement rule keeps the guarantee `final` would
give: no subclass overrides `Transaction.execute` or `TestEntitySource.save`. The hook
(`doExecute`, `doSave`) is then exempt too; a hook that checks anyway is harmless. Pat,
2026-11-28. A constructor is covered by M5. Startup and test-only code (Rules, "Only the runtime code path is
counted") need not observe their parameters: `DeploymentDbInitializer.drift(Connection)` is package-private
for its IT and checks nothing (Pat, 2026-12-04).

**Framework exemptions.** Two kinds of framework method do not observe their parameters: the
`Constraints` builder methods (`notBlank`, `enumValue`, ...) and the `Observer` / `MethodObserver`
entry points (`arguments`, `state`, `forMethod`, `noticeError`, ...), which are the observation
machinery and cannot check themselves without recursing (the method name is a literal at the call
site, and `ObserverMethodName` checks it; Pat, 2026-11-28), `com.naturalist.observability.Metric`, the instrument the Observer writes its counts to (the only class that touches Micrometer, M7), whose methods would recurse into themselves if they observed their parameters (Pat, 2026-12-10), and `Enums.named`, a hot-path lookup
whose `type` is always a class literal at the call site. The null-safe accessors `NamedValues.value(...)` take a
null on purpose: answering null for it is what they are for (Pat, 2026-11-28). So do the readers that rebuild a value from stored columns without throwing (`NamedValues.read`, `InsectRankName.read`, `PlantRankName.read`): a Dbo's `toEntity` passes them its raw columns, and the row's own invariants observe those columns, so the reader answers null or a value as given and counts nothing (Pat, 2026-11-28). Both take a null only from a caller that passes one on
purpose. A third: the arguments a framework supplies to a callback we implement are not checked.
That covers every framework callback, not only web handlers (widened by Pat, 2026-11-29): a web
handler's `Model`, `HttpServletRequest`, `HttpServletResponse`, `RedirectAttributes`, `Principal`,
`BindingResult`; a Jackson `JsonDeserializer`'s `JsonParser` and `DeserializationContext` (and a
serializer's `JsonGenerator` and `SerializerProvider`); a Spring `Converter`'s or `Formatter`'s
source; a servlet `Filter`'s request, response and `FilterChain`; a Spring Security handler's
request, response and exception; a JUnit extension's `ExtensionContext`; and so on. The framework
never passes them null, and if it did, the call would already have failed inside the framework.
What the callback reads *out of* those arguments is still input: the arguments bound from the
request (path variables, request parameters, bodies, headers) are the caller's input and are still
checked (B1), and a deserializer still observes the fields it reads from the node (B2). A
converter that answers null for a value it does not recognise (`EnumConversion`) leaves the count
to the handler it feeds (B1). Decided 2026-11-27.

**A missing value must be able to arrive as null.** A parameter or record component typed as a
primitive (`int`, `long`, `boolean`) cannot say "missing": an absent JSON field or unset column
silently becomes `0` or `false`, and a null `Integer` passed to an `int` throws an unboxing NPE at
the call site, before any check runs. Use the `java.lang` wrapper (`Integer`, `Long`, `Boolean`),
so `notNull(count, "count")` counts the missing value under a name (M16).

Example: `PlantMatch.genusOf(PlantSpeciesName species)` read `species.value()` unchecked. It now
opens with `observer.arguments("genusOf", i -> i.entityName(species, "species")).throwWhenInvalid()`.

**Test.** *What does this method do with `null`, or with an invalid value of the parameter's type?*
If the answer is an NPE or a silently wrong result, it is a finding. Pat, 2026-11-26.

### Boundary rules

#### B1. Edges reject bad input and notice it

**Kind:** Judgment until the edge handlers exist; then Tool (every controller and listener goes
through one).

A REST controller adapter or bus listener turns bad input, including Jackson deserialization
errors, into a refusal (a 4xx for HTTP; a rejected, not retried, event on a bus), and notices it
with `kind=argument` under a name that identifies the endpoint or event type. A redirect or a
fallback page in answer to bad input (an unknown slug, a missing record) is a refusal too, and is
noticed before the redirect, with `kind=state` when the check is on a lookup of the input (M2): a slug that names nothing is a broken link of ours or
someone probing URLs, and both are worth a count.

By the time a request reaches the controller it has passed Spring and Jackson, so the edge is in
control and knows the context. It answers resiliently, by what was asked:

- **A request for one thing** (a page for a slug): the caller deserves to know the request was
  invalid. The response says so (a not-found page, or a redirect that carries the message), never
  a silent redirect.
- **A request for a list:** return what is possible. Invalid entries are left out and observed
  where they were found (C1, J4); the request itself is not refused.

A refusal the edge answers instead of throwing ends its check in `observe(...)`, and the answer
follows. The check is `arguments(...)` on the caller's input as given, and `state(...)` on
anything the edge computed from it (M2): a lookup result, or a value object built from two
parameters such as `GridCell.of(lat, lon)`.

A slug in a URL path is bound as its typed name, `@PathVariable CompoundName name`, and checked
with `arguments(...)`; `NamedValueConversion` (`adapters/spring-runtime`) does the conversion, as
in the insects and soil consoles. A handler never takes a `String` and builds the name itself
(`CompoundName.of(name)`) before checking it: the check would then be on a value it computed. One
path carries no rank to choose a name type by: `/insects/{name}/notes`, which every insect rank page
posts to, binds the slug as a `String`, checks it as given (`kebabFormat`, `maxLength`), and resolves
it to the rank that holds it (Pat, 2026-11-29). A
clade page binds `@PathVariable CladeName slug` (`domains/identifiers`), and an enum in a path binds as
the enum, read by `EnumConversion` (`Enums.named`, exact name first, then in upper case, so
`/insects/guild/pollinator` is `POLLINATOR`: `null` for an unknown name, so the parameter is
`required = false` and the handler counts it). Pat, 2026-11-29.

The level says who has something to fix:

- **`INFO` for what the caller sent.** An invalid or unknown name in a URL, or a lookup of it that
  finds nothing, is expected traffic: a stale link, a record not added yet, someone probing URLs.
  Nothing in our code is wrong, but the count still shows what visitors ask for that we lack.
- **`WARN` for what our own code handed the edge.** A stored record or read model that fails its
  invariants is a state for the maintainer to fix, even though a request surfaced it.

```java
observer.state("cladeDetail", i -> i
                .isTrue(Clade.find(slug).isPresent(), "knownSlug"))
        .observe(Level.INFO);
```

The plants console is the reference (`PlantsController`): the handler observes its argument and
whether the lookup found anything at `INFO`, then hands the found value to its page method, which
observes it at `WARN` (`readModel(plant, "plant")`).

This is the one exception to M1 (and the matching exception for a `state(...)` check).

**Terminate as early as possible.** Commands are persistent; their success depends on a valid
state, so control flow stops at the first point that can tell a request is invalid. An edge that
can detect it (a length limit the entity publishes, an unknown slug) checks it itself, observes
the refusal as above and answers, before calling core. The command still validates its own
input. A refusal only the command could detect is caught at the edge and answered without being
counted again. Order an edge's checks cheapest first: request parameters before reading the
body, reading before decoding, so a bad parameter never costs a 20 MB read or an image decode.
A naturalist's typed text that a value object parses is checked at the edge the same way: the
value object publishes a check that answers the rules the text breaks without throwing, the edge
observes them with `arguments(...)` at `INFO` and answers, and only text that passes reaches the throwing
`parse`, which stays as the backstop at `ERROR`. A typo is expected traffic, not a defect. Example:
`JournalController.correctToPage` with `CorrectionLinks` (`oneEolPage`, `atMostTenLinks`,
`linksAreWebAddresses`). A refusal the edge cannot see in the text, such as an EOL page the local import
lacks (`pageKnown`), is still the command's, counted at `ERROR` (Pat, 2026-12-17).
Exception: `RegistrationController.submit` runs the challenge check before the form checks, on
purpose (ADR-027 D7); Pat, 2026-11-29. `PasswordResetController`'s `POST /reset/request` does the
same for the same reason: challenge, then the email check, then the command (2026-11-30).

#### B2. Inbound Jackson errors stay at the edge

**Kind:** Tool.

An edge (a `@RestController` or message handler) deserializes its request before calling core, so
a Jackson error on inbound input is raised and handled there (B1). Core is handed only typed,
deserialized values; domain and kernel code never deserialize an inbound request themselves, and
never catch, wrap or notice an inbound Jackson error.

**Our own deserializers are the exception.** A custom `JsonDeserializer` we write takes control of
deserialization and knows the target model's requirements, so it treats what it reads as its
argument and observes it with `arguments(...)` before using it. Input it cannot read at all, a
token of the wrong shape, is refused with a count by `throwWhenInvalid()`:

```java
// NamedValueDeserializer.deserialize
JsonToken token = p.currentToken();
observer.arguments("deserialize", i -> i
                .isTrue(token != null && token.isScalarValue(), "scalarToken"))
        .throwWhenInvalid();
return NamedValues.read(type, p.getValueAsString());
```

A value it can read but does not recognise (an unknown enum name, a slug that is not kebab-case) is
a lookup under C1: it is counted at `WARN` and answered null, and the record that holds it refuses
the null in its `invariants()` for the consumer to decide (`RankNameDeserializer` checks `rank`
with `notBlank` and `enumValue`, and `value` with `kebabFormat`, ends in `observe(Level.WARN)`
and returns null when either fails; Pat, 2026-11-29).

#### B3. Each edge has a backstop

**Kind:** Tool (it exists, and every edge is covered).

A last-resort handler at each web and bus edge notices **every** exception that reaches it, and
returns a defined response instead of the framework's error page (P7). It counts an exception even
when something upstream already noticed it: the backstop count, tagged with where the exception
was thrown, and the upstream counts together trace the code path that led there (Pat,
2026-11-29). A backstop count means no handler mapped the failure to a response.

The web edge is `ConsoleErrorController` in `apps/management-console`, the app's one `/error`
mapping (it replaces Boot's `BasicErrorController`). It covers handler, template and filter
failures alike:

- An exception with a 5xx status is noticed as `unhandled.` plus the `Class.method` of the first
  `com.naturalist` frame (`ConsoleErrorController.error.unhandled.InsectsController.identify`),
  `Handling.SWALLOWED`. The caller gets a 500 with a self-contained page (no layout, no model), or
  an empty body when it did not ask for HTML. Nothing is written to a response already committed.
- Spring's own 4xx answers (an unmapped path, a wrong method, a value that did not convert) are
  counted at `INFO` as `status404`, `status405`, `status400`. A 403 is not counted again: the
  security chain's `ObservedAccessDeniedHandler` counted it under the rule that refused it.
- A 5xx with no exception (our code called `sendError(500)`) is counted at `WARN` as `status500`.
  A direct request for `/error`, which arrives with no error status, is answered and counted as a
  404.

There is no message bus yet; when one arrives, its listener gets a backstop of its own.

### Construction rules

#### C1. Value-carrying types never throw on construction

**Kind:** Tool for enums mapped from strings; Judgment for other types.

DTOs, records read from storage or JSON, and value types hold what they were given and declare
`invariants()` (P6). A lookup that maps a string to an enum or a sealed value type (a
`@JsonCreator`, an `of(String)`, a `fromValue`) returns **null** for a value it does not
recognise, null and blank included, instead of throwing. For an enum, use
`com.naturalist.ddd.Enums.named(Type.class, value)`, never `valueOf`. It has several consumers and cannot
know what each needs. No type gets a made-up `UNRECOGNISED` member: the value sets are often
biological, and a fake member would sit among the real ones.

A static factory that only assembles a record from its parts (`Eol.citation`) is construction too, and so is a record's wither (`withStatus`, `withPublicHandle`, `withConsumedAt`): it takes the new value unchecked and never throws, and the caller observes the record it gets back, as it observes one it built (`namedEntity(reinstated, "reinstated")`). Neither is a callable method under J7 (Pat, 2026-11-28).

**Exemption: edge-only view records.** A record that a controller builds only to hand to its own
template or JSON response (`UsageController.Gauge`, `UsageController.UsageReport`) declares no
`invariants()`. Its parts were read through domain types that were observed already, and nothing
outside that controller reads it. A record that crosses into a core module, or is read back from
storage or JSON, is not a view record and P6 applies in full (Pat, 2026-11-28).
The same holds for a view record that lives beside its controller in the console package and is
built by its own static factory (`RankedBars`, `StackedTimeline`, `GaugeBar` in
`com.naturalist.console.metrics`): the factory observes its inputs, and the record carries only
pixel geometry and display strings to the template. Every edge-only view record, the
controller's own (`MetricsController.Link`, `MetricsController.MetricsPage`) included, may also
use primitive components (`int`, `long`, `boolean`), an exemption from M16 (Pat, 2026-12-04). Its methods may take a primitive parameter too, unobserved, where a null is absolutely impossible (a loop index from its own template): a primitive cannot be missing, so an argument check on it counts nothing (M16, Pat, 2026-12-12).

**Exemption: names written as code literals.** A name type whose every value is a literal in the
code and is read at startup wiring (`CacheName`, like `SecretName`) may refuse a malformed value in
its constructor through `observer.arguments("constructor", ...).throwWhenInvalid()`, and declares no
`invariants()`. A bad name is a wiring defect the developer fixes, never data from storage, JSON or a
user, so there is nothing for a consumer to decide (Pat, 2026-12-13). A name type that is ever read
from storage or JSON is not exempt.

**A cached value is an identified read model, and a keyed cache's reader observes it.** A cache returns a value by
its key, so what it holds has an identity: it is never a `ValueObject`. A value stored in a `KeyedCache`
is a `ReadModel` projected from the stored record it was built from, and implements `Named<KEY>` with
`key()` answering that record's identity. A `SnapshotCache` holds one value and no key, so its value is a
`ReadModel` without `Named`, whose invariants are the rules its build refuses to break. It is read back from storage as far as its
reader is concerned: a shared-store adapter reads it through Jackson, and even in memory the reader did
not build what it gets. Consumers are responsible for observing what they are given (J4), and a cached
value that cannot be observed takes that responsibility away. So the record declares `invariants()`
(P6), and the method that reads it from the cache observes it before using it: its invariants
(`readModel(...)`) and that its `key()` is the key asked for. It decides what an absent, invalid or
mismatched entry means for it, such as dropping the entry so it is built again. A `SnapshotCache`
value is the exception: the cache checks its invariants at every build and refuses an invalid one, so
its reader does not observe it again (P2's cache exception, Pat 2026-12-16, superseding the snapshot
half of the 2026-12-13 ruling). The edge-only view-record exemption never covers a cached value.
Example: `DepictionRenderer.DepictionStructure`, read by `renderMolfile` (Pat, 2026-12-13).

**The metrics path degrades; it never throws.** The metrics page is the window into errors, so it
must keep answering when what it is given is wrong. Everything on that path (the kernel's
`com.naturalist.observability.metrics`, `adapters/metrics-prometheus`, and the console's
`com.naturalist.console.metrics`) checks its parameters with `arguments(...)` ending in
`observe(Level.WARN)`, never `throwWhenInvalid()`, and answers the degraded form its contract
already has: `MetricsAnswer.unanswered()` for a question it cannot ask, `Optional.empty()` for a
part it cannot build, `(none)` for a label, an empty chart, or the default query. `MetricsQuery`
is a record under C1: it holds what it is given and declares `invariants()`, and its withers
(`by`, `with`, `without`, `window`) and `of` take their values unchecked. A store's adapter
observes the query with `valueObject` and answers unanswered for an invalid one, so the guard that
keeps a tag nobody chose out of the store's query language is the adapter's check, not the
record's constructor. Only startup wiring (the `@Bean` that builds the source) may still throw
(Pat, 2026-12-03). A NaN or infinite sample that Prometheus returns (0/0 in a ratio) is a
legitimate answer, not a misbehaving reply, so dropping it is observed at `INFO`
(`isFiniteSample`). The package-private copy helpers that drop null elements from a record's
collections (`MetricRecordCopies`, `MetricViewCopies`) count each drop under their own name, not the
receiving record's, so records without an Observer need none (Pat, 2026-12-04).

The signal comes from the layers around the lookup. On the read path from the database:

1. MyBatis maps the column into the Dbo as stored.
2. The Dbo's mapping observes its own row at `WARN` (J4); its constraint check fires on the bad
   column and names it. An enum column is declared `enumValue(column, Type.class, "column")`: blank
   passes, any other value must be a constant's name. Add `notBlank` when the column is required.
3. The Dbo's factory maps to the entity; the lookup returns null, so the entity is invalid.
4. The repository hands the invalid entity on (J4).
5. The consumer observes the invalid entity and decides: skip it so the rest still shows (a
   browse page), or throw when it cannot proceed. Its observation says where the entity came
   from; with the Dbo's signal, that points at the rows holding null or bad values.

A caller whose value must exist observes the null itself (`notNull`, or `isPresent` on an
`Optional` variant) and refuses if it cannot proceed.

Wrong:

```java
// AccountDbo, read path
AccessLevel.valueOf(access),
AccountStatus.valueOf(status)
```

A bad stored value fails every read of that account with an exception that names neither the
operation nor the account.

### Mechanical rules

These are about the shape of the code. Each one is tool-checkable; until its tool exists, the
reviewer checks it.

| ID | Rule |
|---|---|
| M1 | `arguments(...)` always ends in `throwWhenInvalid()` (a Dbo's mapping to the entity checks its arguments only with `notNull`: J4), except at an edge that answers a refusal instead of throwing, which ends its check (`arguments(...)` or `state(...)`) in `observe(Level.INFO)` for the caller's input and its lookup, or `observe(Level.WARN)` for a value our own code handed the edge (B1). When the edge's framework takes that answer as an exception (a Spring Security `UserDetailsService` answers "not found" with `UsernameNotFoundException`), the check ends in `throwWhenInvalid(level, () -> refusal)` instead, at the level `observe` would use: the throw is the framework's control flow, not a failure. Example: `NaturalistUserDetailsService.loadUserByUsername`. A container's constructor or lookup, or a read-side assembler, that can carry on with what it was given ends its argument check in `observe(Level.WARN)` and does not throw: it leaves out what it cannot hold or use, and keeps the rest, valid or not, for the consumer to observe (J4). Examples: the `BehavioralCollection` constructor (a null collection becomes empty, null elements are left out), `BehavioralMap.elementsForKey`, `FeatureViewAssembler.assemble` (an assignment without an ordinal sorts last), and a per-domain `EntityRefLinker.linkFor` (`LibraryLinker`, `InsectsLinker`, `CompositeEntityRefLinker`), whose contract already answers null as "no link" (Pat, 2026-11-29). The same holds for any method whose contract answers "not done" for an invalid parameter (null, `false`, empty): it checks the parameter with `arguments(...)`, ends in `observe(Level.WARN)` and answers, with no separate throwing `notNull` (`AlertEmailer.send` returns `false`; Pat, 2026-11-29). So does a deserializer that answers null for a value it does not recognise (C1, B2: `RankNameDeserializer`; Pat, 2026-11-29). |
| M2 | An `arguments(...)` lambda references only the method's parameters (or elements of them). Anything the method acquired goes through `state(...)`, and so does anything it calculated, even from its parameters alone (a map lookup, a `putIfAbsent` result, a value object built from several parameters such as `GridCell.of(lat, lon)`): observing a calculated value as an argument would be misleading. This holds when the check is a refusal too: where the value came from decides the kind, not what the check does with it (`state(i -> i.isTrue(spaceWithinRoot(space), "spaceWithinRoot")).throwWhenInvalid()`). |
| M3 | Checks made at the same point are one chained call, one constraint per line. Split only when a later check needs a value the earlier one guarantees, or when the checks' failures lead to different responses (one falls back and carries on, another returns early): each response reads one observation's result. `Constraints.when` does not replace the split: it gates whether a check is added, not what a failure does. Example: `InsectsController.collectionLens`. Pat, 2026-11-28. |
| M4 | A method that observes once calls `observer.arguments("method", ...)` / `observer.state("method", ...)` / `observer.noticeError("method", ...)` directly. A method that observes two or more times gets one `MethodObserver methodObserver = observer.forMethod("method")` and routes everything through it. A helper that observes on its own behalf uses its own method name. A helper shared to avoid duplication (DRY) may instead take the caller's `MethodObserver` as a parameter, so each observation is tagged with the caller's name; it never takes a method-name string. |
| M5 | No `Objects.requireNonNull` or hand-written null check that throws. Constructors validate through `observer.arguments("constructor", ...)`. Exception: an object the application context builds (a bean: an `@DomainService`, a Spring component, a `*QueryImpl` / `*CommandImpl` / `*Transaction` / factory / controller that the composition root or the test graph wires) checks its injected constructor dependencies with a plain `Objects.requireNonNull` and no Observer. A null there stops the context from loading, so the metric would never reach the actuator or be scraped. Example: `AbstractEntityCommand`. The same plain check covers a `TestEntitySource` constructor: `NaturalistDatabase.getNamed` is its only builder (no other code may construct one), and it builds the source lazily, by reflection, passing itself, so the database is never null unless that rule is broken. Decided 2026-11-27. |
| M6 | No logging in domain, kernel or adapter code (adapters added 2026-11-29, Pat: the counter is the signal, and a log line may carry personal data such as an address). The maintainer does not read logs, so a log line informs nobody. Exemption: a port's log-only default, whose whole job is to write to the log (`LoggingEmailSender` prints the verification or reset link in dev and CI so a developer can finish the flow; Pat, 2026-11-28). |
| M7 | Only `com.naturalist.observability.Metric` touches `io.micrometer`. Exemption: `kernels/framework-test`'s `com.naturalist.test.observability` (`ObserverCounts`), which reads Micrometer to capture a test's counts: it attaches a routing registry to `Metrics.globalRegistry` and writes no metric of its own. M7 governs code that writes metrics (PL-26; Pat, 2026-12-04). |
| M8 | `Observer` fields are `static final`. Checked on every class the change touches. An interface cannot hold a private field, so an interface's static method may build its Observer inline: `Observer.forClass(Clade.class).forMethod("of")`. An abstract base class whose observations must be tagged with the concrete subclass holds an instance field, `private final Observer observer = Observer.forClass(getClass());`, and hands it to subclasses through a `protected observer()` accessor; its subclasses use `observer()` and declare no Observer of their own (`AbstractEntityRepository`). The `ObserverFieldStaticFinal` recipe (in `EnforceArchitecture`) marks an `Observer` field in main source that is not `static final`; it leaves an interface's field (static final implicitly) and that abstract-base shape, a `final` instance field of an `abstract` class built with `Observer.forClass(getClass(), …)` at its declaration or in a constructor (`AbstractEntityQuery`, 2026-11-29). |
| M9 | Range and sign checks use `atLeast` / `atMost` / `greaterThan` / `inRange`, never `isTrue(x >= n, ...)`. |
| M10 | Inside `invariants()`, use the direct-value form (`notNull(bar, "bar")`), not the by-function form on `this`. |
| M11 | `accounts-core`, console authentication and registration construct their `Observer` with `MonitoringMode.ALWAYS`; everything else uses the default `ON_FAILURE`. In the console that is `ChallengeGate`, `UnverifiedAccountPurgeTransaction` and `AccountSessions`, password reset (`PasswordResetCommand`, `PasswordResetController`: as much an attack surface as registration; Pat, 2026-11-30), plus `SmtpEmailSender`, which sends the verification mail (its valid `delivered` rows are the delivery baseline). The `TurnstileChallengeVerifier` adapter (`adapters/challenge-turnstile`) is security-critical and uses `ALWAYS` too, through its `static final` field (M8): it decides whether a registration or login challenge passed, so its held rows are the baseline its refusals are read against (Pat, 2026-11-29). Startup configuration (`ChallengeConfiguration`, `EmailConfiguration`), `IdentifyRateLimitFilter`, `ObservedAccessDeniedHandler` and `ClientKey` stay `ON_FAILURE` (Pat, 2026-11-29). |
| M12 | A decision already made is recorded with `refused(name)` (`MethodObserver`) or `refused(method, name)` (`Observer`), never as a constraint that cannot hold (`state(s -> s.isTrue(false, name))`); the `RefusedDecision` recipe rewrites the old form (PL-21, 2026-11-29). A refused decision that throws ends in `throwWhenInvalid(...)`, never `observe(Level.WARN)` and a hand-written throw (J2, 2026-12-08). A `catch` uses `refused` only when it turns the failure into a decision (J2, J3); otherwise it notices. |
| M13 | The class's `Observer` field is named `observer` (not `OBSERVER`). A method's `MethodObserver` local is named `methodObserver` (not `m`, and not the method's name), and so is a class's single `MethodObserver` field (`ImageMetadataSegments.Blocks`; Pat, 2026-11-29). A helper's `MethodObserver` parameter is named `methodObserver` too, unless the helper also has a `methodObserver` of its own: the parameter that carries the caller's scope is then named `<caller>Observer` (`reserveStoreAndCatalogue(MethodObserver identifyObserver, …)` counts the budget refusal as `identify.withinBudget` and its own failures through its `methodObserver`). Pat, 2026-11-28. The `ObserverVariableName` recipe (in `EnforceArchitecture`) renames all four and every reference, and marks a rename it cannot make safely: a non-private field, a name already taken in scope (for a `MethodObserver` field, a method with a `methodObserver` of its own that reads the field without `this.`), two `MethodObserver` locals in one method, or a caller-scoped parameter with no single caller in its file (2026-11-29). |
| M14 | A value of a framework kind is observed with its kind's constraint, which checks null and the type's `invariants()`: `valueObject`, `identifier`, `entityName`, `entityId`, `namedValue`, `observable`, `aggregate`, `readModel` (and their `OrNull` / collection forms). A `NamedValue` (`FileName`, `EmailAddress`) is one of these kinds: `namedValue(name, "name")` checks null and `isValid()`. Not a bare `notNull`, and never a hand-written `== null` check that skips or returns. Example: `DomainId` is a `ValueObject`, so `recordSlug` observes `valueObject(domain, "domain")` instead of `if (domain == null) return;`. Two exemptions (Pat, 2026-11-28). A match guard inside a read filter, which only decides whether an element matches and leads to no response of its own, may test null by hand: `x.parent() != null && names.contains(x.parent())`. And a helper that reads one part of a record its caller has already observed with the record's kind checks that part with `notNull`, not the part's own kind: the caller's count already covers the record (`InsectLifeStages.stagesOf` checks `notNull`, observes at `WARN` and answers `List.of()`). The same holds for a record's own method that reads one part of one of its components: it checks the component and that part with `notNull` and refuses only what would break here, since the component's full rules are the record's `invariants()`' job (`Compound.isChelated` checks `notNull(bioavailability)` and its `chelateEnhanced` flag, not `valueObject(bioavailability)`; Pat, 2026-11-28). A record's wither is exempt the same way: its "cannot hold" check is `notNull` only. It hands the value on as given, and the consumer's `invariants()` judge it, as they judge any record it receives (`Zone.withPestPressureRecord` checks `notNull(record)`, not `valueObject(record)`; C1, Pat, 2026-11-29). A consumer that leaves out invalid elements filters with `validState` / `validArguments`, and skips the whole-collection check, which would refuse every element for one bad one: `ChemistryController.list` checks `notNull(depicted)` and then filters with `methodObserver.validState(Level.WARN, (s, n) -> s.entityName(n, "depictedCompound"))`, which counts each failing element under the caller's scope and leaves it out. `validArguments` is the same for the elements of a parameter (M2). The `ObserveAndFilter` recipe (in `EnforceArchitecture`) rewrites a hand-written `filter(x -> !mo.state(s -> s.K(x, "l")).observe(L).isNotValid())` to the predicate and marks every other `filter` that tests `isNotValid()` (Pat, 2026-11-29). A consumer that degrades a record's parts separately checks them separately, and skips the whole-record kind check, which would replace everything for one bad part: `MetricsController.page` checks `notNull(view)`, `valueObject(view.query())` and `notNull(view.start())`, then each section with its own kind, so one bad section renders "not answered" while the rest of the page still shows (Pat, 2026-12-04). Such a consumer still checks every rule of the record's `invariants()` that spans parts, each with the part it would leave out; none is left to the producer's count. The insect rank pages (`InsectsController.shownParts` and each page's lineage check) check the lineage rules (`familyBelongsToOrder`, ...) with the lineage and `protectedStagesMatchStageRoles` with the life stages (Pat, 2026-12-04). |
| M15 | A `catch` calls `noticeError` at most once, and never pairs it with a constraint observation for the same exception (P2). Judged inside the one handler; layers elsewhere do not matter. |
| M16 | Parameters and record components use `java.lang` wrapper types (`Integer`, `Long`, `Boolean`, ...), not primitives, so a missing value arrives as null and the argument observation counts it (J7). Edge-only view records are exempt (C1 exemption, Pat, 2026-12-04). Exception: a bodiless adapter interface (a MyBatis mapper method) has no body to observe in and keeps primitives; its only caller checks the values first (a repository method taking a checked `PageRequest`). Decided 2026-11-27. Second exemption: a flag whose domain `CLAUDE.md` defines an absent value as `false` stays a primitive `boolean`, since absence is a rule there, not a lost value (chemistry `Compound.omriListed` / `cdfaRegistered`; Pat, 2026-11-28). So does a `@ConfigurationProperties` switch whose absent value is `false`, the safe side (`ChallengeProperties.logOnly`, `EmailProperties.logOnly`; Pat, 2026-11-29). Third exemption: a private helper's parameter may be a primitive (`long seq`, `int position`). M16 serves J7, and a private helper is already exempt from J7, relying on its callers' checks (Pat, 2026-12-08). Fourth exemption: a primitive is used only where a null value is absolutely impossible, and then it carries no argument observation: the observation is for counting a missing value, and a primitive cannot carry one, so a check on it observes nothing. The wrapper stays the default, because almost any value can arrive missing. Example: an edge-only view record's method whose only caller is its own template's loop index (`CladeTrail.folded(int index)`, likewise `PlantCladeTrail` and `ArachnidCladeTrail`; Pat, 2026-12-12). |
| M17 | No `notNull` on a value that another constraint in the same check already fails on null: `kebabFormat`, `notBlank`, `email`, `atLeast` / `atMost` / `inRange` / `greaterThan`, `isPresent`, and every M14 kind constraint. `maxLength` and the `OrNull` forms pass null, so pair them with `notNull` (or `notBlank`) when the value is required. |

## Known gaps today

These are where the code does not meet the standards yet. The reviewer reports them inside a
changed method under *existing code*, and does not repeat them when it meets them elsewhere. The
sweeps of 2026-11-29 closed the gaps for rdbms insert catches, enums mapped with `valueOf`, Dbo
reads and Dbo `from` self-checks, caught failures observed as constraints (M12), `noticeError`
names in the past tense (J3) and Observer variable names (M13). The edge backstop (B3,
`ConsoleErrorController`) closed the missing-backstop gap the same day, and the observe-every-throw
sweep (slices 4–8) closed unobserved throws (J1): the `NoUnobservedThrow` recipe (in
`EnforceArchitecture`) marks a `throw` or `orElseThrow` in `src/main` with no counting observation
before it, and a `catch` that neither rethrows, notices, observes nor answers. It leaves the
throws (not the catches) of test infrastructure and startup assembly, an in-class private
exception used as control flow, and a method carrying `@SuppressUnobservedThrow("why")`.

- **Refusals counted at `WARN` before a hand-written throw (J2).** Ruled 2026-12-08. Swept on 2026-12-10: the
  insects commands, the rdbms adapters' `EntityNotFoundException` checks, `AccountCommandImpl` (its
  `knownAccount` lookup now refuses a missing or broken account through the caller's refusal), `UsageCommandImpl.reserve`, `PasswordResetCommand.permit`, `RegistrationTransaction.register`,
  `ResilienceNameValidator`, `ChallengeConfiguration`, `EmailConfiguration` and `ImageDownscaler.fit`. The two
  configurations keep their standing `turnstile` / `smtp` status counts at `WARN`; only the fail-closed check
  throws. Left: a census of the `orElseThrow` form (a lookup counted at `WARN`, a hand-written throw in its
  caller), which the 2026-12-10 census (an `if` around the throw) did not look for; and the image store's
  refusal chain, `PhotoScaler.decode` (throws a checked `IOException`),
  `PhotoScaler.fitJpeg` (counts `decodable` in its `catch`) and `FilesystemImageStore.store`, which catches
  `fitJpeg`'s refusal and counts `decodable` again at `WARN` inside the bulkhead worker, then throws
  `ImageRefusedException` later, outside it. Ruled and built 2026-12-10 (J2): `fitJpeg` builds the refusal on
  its caller's observer and returns it uncounted (`PhotoScaler.Fitted`, never a throw), `store` counts it once at
  `ERROR` where it throws, past the failure handler and the timeout adapter; both insects edges answer image
  refusals with `422`. A refusal the worker reaches after the timeout has fired is not counted: the caller was
  answered with the timeout, which is. The reviewer reports J2 only inside changed
  methods.
- **Primitive parameters and record components (M16).** Added 2026-11-27; existing code has not
  been swept. The reviewer reports M16 only inside changed methods and on record components a
  change adds or edits.

## Open questions

None.
