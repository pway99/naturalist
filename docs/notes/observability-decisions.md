# Observability decisions

History of the decisions behind [`observability-standards.md`](../observability-standards.md).
The standards doc is the rubric; this file records when and why each rule was decided. The
`observability-reviewer` agent does not read it.


- A decision is observed by the decider, not by a caller that translates it (J2). Pat,
  2026-11-15.
- A lookup from a string (enum, sealed value type, `@JsonCreator`) returns null for an
  unrecognised value; no type gets an `UNRECOGNISED` member (C1). Supersedes the earlier
  `UNRECOGNISED` decision. Pat, 2026-11-15.
- Variable names: `observer` for the class's `Observer`, `methodObserver` for a method's
  `MethodObserver` (M13). Pat, 2026-11-15.
- The reviewer is a read-only project agent, `.claude/agents/observability-reviewer.md`. The
  session that wrote a change dispatches it before declaring the task done (CLAUDE.md,
  *Completeness verification*); Pat runs it on demand with `/observability-review [PR# | branch | path]`.
  A Stop hook that forces the review is deferred. Design:
  [`docs/plans/2026-11-15-observability-reviewer-design.md`](../plans/2026-11-15-observability-reviewer-design.md).
  Pat, 2026-11-15.
- An edge is an inbound adapter (`@RestController`, message handler); Jackson errors on inbound
  input are raised and handled there, before core (P3, B2). A reply to our own call is noticed
  by the code that parses it (J3). Pat, 2026-11-15.
- A double count is one failure noticed twice at the same call site. A producer and its consumer
  each noticing the same failure is fine; the metrics are read together (P2). Pat, 2026-11-15.
- Reviewer scope: everything inside a changed method, old lines included; callers whose data or
  control flow the change alters; and, reported separately for awareness, concerns met in
  existing code. Pat, 2026-11-15.
- M8 is checked on every class a change touches. A helper uses its own method name unless it is
  shared to avoid duplication, when it may take the caller's `MethodObserver` (M4). Pat,
  2026-11-15.
- A custom Jackson deserializer we write observes the `JsonNode`'s fields as arguments
  (`notBlank`, `kebabFormat`) before using them (B2). Pat, 2026-11-15.
- Startup assembly code (composition roots, `*Assembly.from`, startup registry validation) is
  exempt from J1. Pat, 2026-11-15.
- A redirect or fallback page in answer to bad input is a refusal, noticed at the edge (B1).
  Pat, 2026-11-15.
- A value a method calculates, even from its parameters alone, is state, not an argument (M2).
  Pat, 2026-11-15. Superseded 2026-12-28 for an argument that is only converted or parsed.
- A value of a framework kind (ValueObject, EntityName, …) is observed with its kind's
  constraint, not just null-checked (M14). Pat, 2026-11-15.
- An interface's static method may build its Observer inline (M8). Pat, 2026-11-15.
- An edge observes a refusal it answers (rather than throws) with `arguments(...).observe(...)`;
  a request for one thing tells the caller it was invalid, a request for a list returns what is
  possible (B1, M1). Pat, 2026-11-15. The level was refined 2026-11-27, below.
- A command observes the aggregate it builds before the transaction, with cleanup covering the
  refusal (J4); a rule a change adds about an entity's field is declared in that entity's
  `invariants()` (J5). Pat, 2026-11-15.
- The author fixes only what the change added, edited or broke; everything else the reviewer
  sees is reported as existing code for the maintainer, who reviews existing code separately in
  chunks. Pat, 2026-11-15.
- Terminate as early as possible: an edge that can detect an invalid request checks it, observes
  the refusal and answers before calling core; the command still validates (B1). A failed cleanup
  (a delete attached with `addSuppressed`) is noticed: leftover files fill the disk (J3). Pat,
  2026-11-16.
- An edge orders its checks cheapest first: parameters, then reading the body, then decoding
  (B1). Pat, 2026-11-17.
- A constraint that can never fail is still kept when, under `ALWAYS`, it sits inside a restricted
  branch and counts entries to it (the config-admin login): a critical non-error signal for the
  maintainer (J5). Pat, 2026-11-25.
- A constraint that can't fail today only because other code keeps a contract is a guard, kept
  and named after the contract it guards. Only a constraint that can never fail by construction is
  a finding (J5). Removing guards lowers the confidence a refactor needs. Pat, 2026-11-26.
- A method another class can call observes every parameter it uses before using it; only a
  private helper may rely on its caller's check (J7). Pat, 2026-11-26.
- An edge refusal of what the caller sent (an invalid or unknown name, a lookup that finds
  nothing) is observed at `INFO`; a value our own code handed the edge that fails its invariants
  is observed at `WARN` (B1, M1). Taken from the plants console. Pat, 2026-11-27.
- A double count is judged inside one handler only (M15). Observe wherever a value or failure is
  consumed, however often it was observed upstream; the reviewer never traces the call path to
  decide whether a layer may observe (P2, J1, J3). Supersedes the 2026-11-15 nested-handler and
  "inner layer already noticed" wording. Pat, 2026-11-27.
- A caller that translates a decider's refusal may observe it under its own name, never the
  decider's, so name-keyed alerts fire once (J2). Pat, 2026-11-27.
- Parameters and record components use `java.lang` wrapper types, not primitives, so a missing
  value is null and the argument observation counts it (J7, M16). Pat, 2026-11-27.
- The levels (`ERROR` framework-only, `WARN`, `INFO`) are stated in the standards, not only in
  `Level`'s Javadoc, and P8 (production teaches) is a principle. Pat, 2026-11-27.
- Observe and throw only where the invalid state would itself throw. A method observes what it was
  given, not what it built: `*Dbo.from(entity)` checks `entity` as its argument and does not then
  throw on the Dbo it built, because that takes the decision away from the consumer (J4).
  Supersedes the 2026-11-03 "Dbo.from throws on the write path" example. Pat, 2026-11-27.
- A Dbo's mapping to the entity (`toEntity`, child `to*`) is a read and is permissive: its
  arguments are checked only with `notNull`, and it throws on nothing it read; unrecognised columns map to null (C1) and the
  consumer observes the result (J4, M1). Settles "bad stored value on read"
  as hand-it-on. Pat, 2026-11-27.
- A repository read checks its arguments and returns what it read without observing it; the
  consumer observes (J4). Supersedes "a read observes what it returns at WARN". Applied across
  the reactor, `AbstractEntityRepository`'s inherited reads included. Pat, 2026-11-27.
- A `*Transaction` observes its arguments and notices its errors, even where
  `AbstractEntityRepository` observes the same call: metrics are tagged by class and method, so the
  double count is fine (P2). An rdbms insert catch notices `"sqlInsert"` as `WRAPPED` before throwing
  `PrimaryKeyConstraintException` on a unique violation, `RETHROWN` before `throw e` otherwise
  (`InsectLifeStageTransaction.insert`). Pat, 2026-11-27.
- A `noticeError` name is the call that failed (`sqlInsert`, `fileWrite`, `jsonSerialize`), not a
  past-tense result (`inserted` reads as a success count). Pat, 2026-11-27.
- A protected hook whose only caller is a `final` method of its abstract base that checks the
  arguments first may rely on that check, like a private helper (J7). Pat, 2026-11-27.
- A Dbo's mapping to the entity observes its own row at WARN before mapping
  (`observable(this, "row")`): the contract tests catch mapping bugs, but only this sees stored data
  the code no longer recognises (a renamed enum constant), and the tag names table and column. Not in
  the enum lookup, which cannot say where it was called from. Pat, 2026-11-27.
- Enum columns are checked with the framework's `enumValue(value, Type.class, name)` (blank passes,
  otherwise must name a constant), not a per-enum `isX` helper in each Dbo, and mapped with `Enums.named(Type.class, value)`, which
  returns null instead of throwing. Pat, 2026-11-27.
- J7 exempts the `Constraints` builder methods (the observation machinery, which cannot check
  itself) and `Enums.named` (hot path, `type` always a class literal). `Enums.named` caches each
  enum's name map in a `ClassValue`: one map read per lookup, no allocation. Pat, 2026-11-27.
- M8 allows an abstract base class an instance `Observer` scoped with `getClass()`, exposed to
  subclasses through `observer()`, so its observations are tagged with the concrete subclass
  (`AbstractEntityRepository`). Pat, 2026-11-27.
- A Dbo's `maxLength` follows the domain type it maps to, not a wider column: the child lifestage
  Dbos check plant and species names at 64 (`PlantSpeciesName`, `InsectSpeciesName`), though the
  columns are `VARCHAR(96)`, so the row observation counts a name the code cannot use. Pat, 2026-11-27.
- The `observable` kind tag is retired: `namedEntity(...)` / `observable(...)` on an `Observer` or
  `MethodObserver` tag `kind=state`, the same as the check written inside `state(...)`, so one check is
  one kind whichever entry point makes it. Pat, 2026-11-27.
- A container's constructor or lookup, or a read-side assembler, never throws on its input: it
  counts what it cannot use at WARN, leaves it out, and keeps the rest, valid or not, for the
  consumer (M1). The `BehavioralCollection` constructor turns a null collection into an empty
  one and drops null elements; `BehavioralMap` and `FeatureViewAssembler.assemble` follow.
  Throwing there "makes a resilient code path fragile". Pat, 2026-11-27.
- A collection's `invariants()` walks each element (`observableCollection`), replacing a
  `notNull` that could not fail (J5). Pat, 2026-11-27.
- Bean constructors check injected dependencies with a plain `Objects.requireNonNull`, no
  Observer: a null stops the context loading, so the metric could never be scraped (M5).
  `TestEntitySource` gets the same plain check, since `NaturalistDatabase.getNamed` is its only
  builder and passes itself. Supersedes the 2026-11-03 conversion of adapter constructors to the
  Observer. Pat, 2026-11-27.
- `Identification.confidence`, `Identification.Candidate.confidence` and
  `OrganismFeatureAssignment.ordinal` are wrappers, so a missing value is handed on as null and
  counted, not read as 0 (M16, J4). Pat, 2026-11-27.
- Bodiless MyBatis mapper methods keep primitive parameters; their caller checks the values
  (M16). Pat, 2026-11-27.
- The rules hold for every class under `src/main`, test-support code included; `src/test` is out
  of scope. Rewrite conflicts on kernel sources from this work are expected and fixed in the
  recipe by hand. Pat, 2026-11-27.
- Arguments a web framework supplies to a handler (`Model`, `HttpServletResponse`, ...) are
  exempt from J7; request-bound arguments are not. Pat, 2026-11-27.
- A test that compares elapsed time asserts a range the behaviour proves (answered before the
  hang ends), never a tight bound that measures machine load. Pat, 2026-11-27.

## The scripted review, 2026-12-19

The standards were rewritten rule by rule alongside the scripts in `tooling/observability-review`, and the reviewer
became an agent that runs them. The rules have numbers now; the table at the end of the standards maps the old ids. All
of these are Pat's:

- The scripts assert that observing is applied consistently; the agent determines the nuance of each finding.
- Whether a metric exists in a time frame matters, not its count, so recording a failure twice is fine.
- Private methods observe their own arguments too (1). Supersedes the J7 exemption for helpers and hooks (the repository
  hooks are exempt again since 2026-12-20, below).
- A method never takes a `MethodObserver` (2). Supersedes the helper exemption of M4 and the `<caller>Observer` of M13.
- A check whose result is ignored is a violation, even when the bad value is handled separately (3).
- A nullable argument must be valid when it is not null (4).
- State is checked so that a command or a repository is never called with something missing or invalid; not more (9).
- Every catch records what it caught, even a refusal its thrower counted (13). Supersedes "answered without being
  counted again" in B1.
- A failure that stops the app from starting is exempt: it fails loudly, and an app that does not start posts no metrics.
- `Objects.requireNonNull` on an injected dependency is noise: the application context writes the missing bean to the
  console (17). Supersedes M5.
- An object defines its own invariants, and a script asserts that it does (18 to 20).
- Kept from before: a record's withers, framework callbacks and `SnapshotCache` values are exempt (4, 9). Dropped: the
  exemption of static `of(...)` factories, which a script cannot tell from a `Dbo.from` that must check.

## Working through the findings, from 2026-12-20

- The six hooks `AbstractEntityRepository` declares do not check their arguments (1, 4): the `final` method that calls
  them has, and this is an accepted pattern. It covers the repository hooks only. Pat, 2026-12-20.
- A static factory whose whole body passes its arguments unchanged to its own class's constructor does not check them
  (1, 4), "for now". The narrow test tells it from a `Dbo.from`, which is why the exemption had been dropped. Pat,
  2026-12-20.
- A constructor whose whole body passes its arguments unchanged to `super(...)` or `this(...)` does not check them (1, 4):
  the constructor that keeps them answers for them. Exceptions included. Pat, 2026-12-20.
- An exception's constructor never throws. One that only keeps its arguments or puts them in its message does not check
  them; one that reads from an argument checks it first (4). Of 15 that did more than pass values on, 9 pass and 6 are
  fixed. Pat, 2026-12-20.
- A record's compact constructor checks a part only when it replaces a null (4): a null left in place is for
  `invariants()` to judge. Pat, 2026-12-20.
- `equals(Object)` does not check its argument: none is invalid (4). Pat, 2026-12-20.
- `observable` is a finding where the value's type has a constraint of its own (5), after Pat changed it to
  `namedEntity` for a genus in `InsectsController`. Pat, 2026-12-20.
- `whenValid(...).otherwise(...)` replaces the two-argument `whenValid`. A method that answers a value puts the valid
  answer first; an endpoint that refuses puts the refusal first, with `whenNotValid(...)` (3). Pat, 2026-12-20.
- A private method no longer has to check its arguments, and may take its caller's `MethodObserver` (1, 2, 4). A count
  under the private method's own name did not say which call site passed the bad value. The cost: a bad value a method
  works out itself and passes to a private one may fail there uncounted. Checks already there stay. Supersedes "private
  methods observe their own arguments" and, for private methods, "a `MethodObserver` is never shared". Pat, 2026-12-20.
- The scripts ask the engine wherever it has an answer, and use Python only where it has none. Pat, 2026-12-20.
- A shared helper does not take its caller's `MethodObserver` to count the caller's data (2). The caller observes what it
  acquired under its own name; the helper checks its own arguments under its own name, so it counts only what a caller
  left unchecked and would fail further down. Applied to `Pages.validRows`: each of its 21 callers checks the page it
  read (`<kind>Page`) and filters the rows with its own `validState`; `validRows(page, keep)` refuses an unchecked page
  as `Pages.validRows.page`. The same reasoning had each journal and zone command check ownership itself, and gave the
  six identification steps and the photo metadata readers their own names. Pat, 2026-12-20.
- A private constructor is excepted from checking its arguments as a private method is (1, 2, 4): only its own file
  calls it. It replaces "nor may a constructor, whatever its visibility" for private constructors. First case: the
  private `Blocks` constructor in `ImageMetadataSegments`. Pat, 2026-12-20.
- A process that needs only a subset of an observable's constraints observes it by that subset (5). It follows from "the
  consumer decides" (26): only the consumer knows what its process requires, and a partial entity may be viable for it.
  The consumer picks the rules; the type does not declare sets of them. Pat, 2026-12-20.
- The rules are picked by method reference, not by string, since a reference survives a refactoring. A method opened so
  that a consumer can pick its rule is package-private by preference, else public. Design:
  [`docs/plans/2026-12-20-partial-observation-design.md`](../plans/2026-12-20-partial-observation-design.md). Pat,
  2026-12-20.
- An operation proceeds when the values it uses are present and valid. It does not fail because of an unrelated value on
  the same object: the producer provides, and the consumer observes what it needs (5, 26). It decides from that check, so
  there is no exception to rule 3 for "count and carry on"; whoever uses the unrelated value counts it.
  `RelationshipView.of` does not check `focusFirst`, which it does not rely on. Pat, 2026-12-20, reason added 2026-12-23.
- A method that looks something up by a name uses the name, so it checks it with `entityName` (or `identifier`) and
  refuses a malformed one: `Zone.subZone` answers empty. One exception: `SubZoneCollection.withPestPressureRecord` takes
  a malformed name as given, so a record can still be added to a SubZone stored under one. Pat, 2026-12-23, replacing the
  ruling of 2026-12-20 that both refuse.
- A model that cannot yet answer says so with a WARN refusal on each call. First case:
  `ChemistryRelations.relationsTouching.relationsModelled`, since chemistry keeps no relations yet. Pat, 2026-12-20.
- A constructor that inherits its observer checks what it hands to `super(...)` right after that call (8), because the
  observer doesn't exist before it. Anything that works on the argument inside the call must cope with a bad one. A class
  with its own static observer checks first. First case: `BehavioralMap(Map)`. Pat, 2026-12-20, narrowed 2026-12-23.
- Null can have a meaning of its own. Where a missing collection means "not known" and an empty one means "none", the
  record keeps the null and a method on it says so; a check asks that method instead of repeating `notNull` on the
  parts. First cases: `Zone.hasSubZoneCollection` (true for an empty one), and `hasItsParts` on `Neighbourhood` and
  `Surroundings`. Pat, 2026-12-21, renamed 2026-12-23.
- A method that only compares its arguments does not check them (1, 4): it answers the same either way. Whoever looks
  something up by that comparison checks the name, but for the exception above. First cases: `SubZone.matchesName` and
  `GraphNodeCollection.startsWith`. Pat, 2026-12-21.
- A behavioral collection may hold invalid values: data flows through the system, and the consumer observes it (5, 26).
  So its `withX(...)` that answers a changed copy keeps an invalid argument and refuses only a missing one. Applied to
  `SubZoneCollection.withReplaced` and `withPestPressureRecord`. Pat, 2026-12-23.
- "Write methods check fully" means the ones that persist (9). No insert or update that we could know will fail is sent to
  the database: what would break one of its constraints is found before the statement. Pat, 2026-12-21, clarified
  2026-12-23.
- `SubZoneCollection.withPestPressureRecord` refuses a name no sub-zone has, counted as `subZoneFound`. It used to make a
  sub-zone with no position, area or risk. Pat, 2026-12-23.
- Rule 4's list of eleven exceptions became three reasons (1, 4): someone else answers for the argument, the method does
  not work on it, or no value of it is wrong. The list named shapes of method, so a factory that also passed
  `ImageCollection.empty()` was reported and a `withX(...)` that did more than copy was not. Rule 1 went from 515
  findings to 349: 169 dropped and 3 added. It replaces the entries above on factories, constructors that pass on, copies and
  comparisons, and the line that had a test data source check its database. Pat, 2026-12-24.
- There is no composite key kind: it would say that a key has parts, not what it is for. What a mapper is asked with is
  `Criteria`; `RankCriteria` replaced seven rank-and-name key classes, and `OrganismRefCriteria` two that held an
  organism's stored `EntityRef`. It is for organisms only, since other references have no rank. Pat, 2026-12-24.
- A record that a lookup is asked with is `Criteria`, a kind of its own, and it may hold a primary key: an object's type
  says what the object is for, to a reader and to a script. First cases: `PageRequest`, `JournalCursor`, `MetricsCriteria`
  and the row keys the mappers take. Pat, 2026-12-24.
- A record that asks for something to be done is a `Request`, and one that says something happened is a `DomainEvent`.
  `DomainEvents` sends each by its own method, so nothing else can be sent. First requests: the three `...RanksToDescribe`;
  first events: `CladesChanged`, `EolHierarchyChanged`, `IdentificationSubmitted`. Pat, 2026-12-24.
- Every catch records what it caught, even when another method counts the same failure (13): counting twice matters less
  than losing what the failure says, or the path the code took. An undecodable photo is counted by `PhotoScaler.fitJpeg`
  and by `store`. Pat, 2026-12-26.
- A private exception used as control flow is no longer passed (13). `ImageMetadataSegments` counts each `Malformed` where
  it is caught, with `refused(...)` at INFO, under the rule the photo's bytes broke. Pat, 2026-12-26.
- `emailAvailable` on the registration page is INFO: it is what the visitor sent (21). Pat, 2026-12-26.
- The three catches of an `InvocationTargetException` that rule 14 still reports (`NamedValues.read` and the two ecology
  journal recorders) are ignored for now. Pat's concern is the reflection itself, which may mean that the model or the
  object graph is not right; that is a question of its own. Pat, 2026-12-26.
- `ImageMetadataSegments` no longer throws or catches a private `Malformed` (16, 21). Broken bytes in a photo are what a
  visitor sent, so they are an expected answer: the check that finds them counts the broken rule at INFO and the reader
  answers empty. Accepting the throws would have added an exception to the standard, and an exception is never thrown at
  INFO. It replaces the entry above on a private exception used as control flow. Pat, 2026-12-26.
- A method that filters a behavioral collection it was given checks the collection with `notNull` and each element in the
  filter (5, 7): the collection's own constraint would refuse all of it for one bad element. Pat, 2026-12-26.
- `InsectTreeBuilder.forSpecies` is passed under rule 26 (5). It reads a few values of each rank to build the species
  page's rank rows. Asking for whole ranks would refuse the page for a bad value the rows do not use, and `only(...)`
  cannot reach inside a rank. Pat, 2026-12-26.
- A Dbo's `toEntity` is permissive about the collections it is given (7, 26): what is in the database flows out to the
  consumer as it is, bad elements included, and a missing collection is counted at WARN and read as empty. Whether
  `toEntity` should take arguments at all is a question of its own. Pat, 2026-12-26.
- A private method that checks the value it hands back checks it for its callers too (9), as a private method relies on
  its callers for its arguments (1). First case: `signedIn` in the journal and zones controllers. Pat, 2026-12-26.
- A collection built only from checked values is covered by their checks (9). Pat, 2026-12-26.
- Checking the typed value a text or an upload is read into covers the argument it was read from (4). Only when that value
  is itself checked: if it is not, the argument is still a finding. First case: `subject` in
  `JournalController.sharePhoto`. Pat, 2026-12-28.
- An argument that is converted or parsed is still observed with `arguments(...)`, under the argument's name (4, 28). State
  is what comes from an upstream or outside source, or what the method computes as part of its process. Supersedes "a value
  a method calculates, even from its parameters alone, is state" (M2, 2026-11-15). Pat, 2026-12-28.
- Two texts need no check of what they are read into (4). `NamedValues.read` answers null for a text it cannot read as the
  type, and whoever asked checks the answer. `IdentificationController.identify` parses `capturedAt`; when the parse throws,
  the catch counts it with `refused("capturedAt")` at INFO and carries on with now, and the parsed `Instant` has no rules
  left to check. The script passes these two forms only: a parse whose catch does not count the text under the argument's
  name is still reported. Pat, 2026-12-28.
- A check a private method makes through the `MethodObserver` its caller hands it counts as the caller's own check in rule 1,
  as it does in rule 4: the metric names the caller. An argument the private method does not check is still a finding.
  Pat, 2026-12-28.
- A yes/no question that has an answer for null needs no check of that argument (1, 4): a `boolean` method that does nothing
  but answer, and asks whether the argument is null before it reads it, as `EntityId.isValid(EntityId)` does. A method that
  answers null with anything else is covered by the next entry only. Pat, 2026-12-28.
- An argument declared `@Nullable` needs no check when null has an answer of its own, an empty or default value, which the
  method returns before it reads the argument for anything else (1, 4). This holds for a text, a number, a time and a constant
  of an enum. A value of our own types is checked with its kind's `...OrNull` constraint. Pat, 2026-12-28.
- A factory that does nothing but return a new value whose type declares `invariants()` needs no check of an argument it
  tidies, as long as it leaves a null for them to see, as `EmailAddress.of(String)` does (1, 4). A factory of a type
  without `invariants()` still checks. Pat, 2026-12-28.
- The hooks of `AbstractEntityCommand` (`doInsert`, `doUpdate`, `doSave`) and of `Transaction` (`doExecute`) need no check,
  like the six of `AbstractEntityRepository`: the base class has checked the argument (1, 4). Hooks of other classes check
  theirs. Pat, 2026-12-28.
- An overload that only calls another of its own overloads, and hands it every argument as it is, needs no check when that
  one checks them, as `SnapshotCache.start` does (1, 4). If that one checks nothing, both are findings. Pat, 2026-12-28.
- An `Observer` is made once, in a field, and never in a method (29, new). An interface holds it in a constant. Supersedes
  "an interface's static method may build its Observer inline" (M8, 2026-11-15). Pat, 2026-12-28.
- A `withX(...)` of a type that holds a collection, and puts its argument into it, does as the collection's own does (5): it
  keeps an invalid argument and refuses only a missing one. First cases: `Zone.withUpdatedSubZone`,
  `Zone.withPestPressureRecord` and `SubZone.withAddedPestPressureRecord`. Pat, 2026-12-28.
- A posted form is a record that implements `Request`: Spring builds it from the posted fields, and the endpoint checks it
  as any argument, with `request(form, "form")` (4, 5). First cases: `SightingForm`, `StakeoutForm` and `StoryForm` in
  `JournalForms`. Pat, 2026-12-28.
- `SnapshotCache.rebuild` and `SecretProvider.require` pass rule 29: each observes for a class known only at run time, and
  its metrics keep saying which owner or source failed. Pat, 2026-12-28.
- `OnlineSource.year` has no limit, and passes rule 19. Pat, 2026-12-29.
- A temperature is recorded in Celsius, and a port converts to and from Fahrenheit. `SensorReading.temperatureCelsius` is a
  `TemperatureCelsius`, which is wrong only below absolute zero (19). Pat, 2026-12-29.
