# Observability standards

How naturalist code observes, and why. Scripts in `tooling/observability-review` check rules 1 to 20 and 29 the same
way everywhere, in seconds; the `observability-reviewer` agent runs them, judges each finding, and judges rules 21 to 28
itself. [ADR-017](adr/ADR-017-observability-monitoring-and-validation.md) keeps the mechanics of the meter. Where older
guidance disagrees, this document wins. Who decided what, and when, is in
[`notes/observability-decisions.md`](notes/observability-decisions.md). Comments in the code that cite a rule by letter
(`J4`, `B1`) use the ids this document had before; [the last section](#old-rule-ids) says what each became.

| Script | Rules |
|---|---|
| `argument_observations.py` | 1 to 8 |
| `state_observations.py` | 9 to 12 |
| `exception_observations.py` | 13 to 16 |
| `null_checks.py` | 17 |
| `invariant_definitions.py` | 18 to 20 |
| `observer_fields.py` | 29 |
| `review.py` | runs them all, for a checkout, a change (`--base`) or some paths |

## Why we observe

A user never sees a 500, invalid input is refused clearly, and the maintainer never reads a log. What the maintainer
needs to know reaches them as a count on `naturalist.invariant.check`. What is not counted is never learned of.

## What the metrics are for

We ask whether a metric exists in a time frame, not how high its count is. So:

- a metric's name must say which method the failure happened in;
- two methods that each record the same failure are not a problem. Losing what a failure can tell us is: the counts
  together should let us reconstruct, or at least estimate, the path the code took.

Each method stands on its own, so it can be moved, reused or given a new caller without losing its
checks or changing what its metrics mean.

## Rules for arguments

### 1. A method observes its own arguments

Every method that has arguments observes them, unless it is private. A private method is called only from its own
file, by code that has checked its own arguments and the values it read, so it may rely on them. A private constructor
is excepted the same way (Pat, 2026-12-20). A package-private or protected method may not, and nor may a constructor
that is not private.

A private method may still check its arguments. Then rules 3 and 5 to 8 apply to the checks it makes, and an argument
it leaves unchecked is no finding. A check that is already there is not removed because of this.

The observation is a call in the method's own body to `arguments(...)`, or to `validArguments(...)` for the
elements of a collection or stream, on either:

- the class's `Observer`, naming this method; or
- a `MethodObserver` this method created with `observer.forMethod("thisMethod")`.

The call may also be in a private method that this method hands that `MethodObserver` and the argument: the metric still
names this method (rule 2). An argument the private method does not check is still a finding (Pat, 2026-12-28).

```java
// right: unreadable checks id for approve, and a bad one is counted as approve.id
String approve(@Nullable SightingPhotoId id, ...) {
    MethodObserver methodObserver = observer.forMethod("approve");
    if (unreadable(methodObserver, id)) {
        return REDIRECT_TO_QUEUE;
    }
    ...
}

private static boolean unreadable(MethodObserver methodObserver, @Nullable SightingPhotoId id) {
    return methodObserver.arguments(i -> i.entityId(id, "id")).observe(Level.INFO).isNotValid();
}
```

Script: `ARGUMENTS_NOT_OBSERVED`. Where a private method checks only some of the arguments, only the others are listed.

### 2. Only a private method takes a `MethodObserver`

A `MethodObserver` keeps the class and method name it was created with, so a check made through a borrowed
one is recorded under another method's name. For a private method that name is its caller's, which says where the
bad value came from, so it may take one; so may a private constructor. Two callers of the same name, such as
overloads, still look alike.

Any other method that takes a `MethodObserver` as an argument is an error, and its arguments count as unobserved
whatever it does with it. So do those of a method, private or not, that observes them through a `MethodObserver` held
in a field.

Script: `TAKES_METHOD_OBSERVER`, `SHARED_METHOD_OBSERVER`.

```java
// wrong: the method is not private, and a bad page is recorded under its caller's name
static int pageOrFirst(MethodObserver methodObserver, Integer page) {
    return methodObserver.arguments(i -> i.atLeast(page, 0, "page"))
            .observe(Level.INFO).isNotValid() ? 0 : page;
}

// right: it is recorded under pageOrFirst
static int pageOrFirst(Integer page) {
    return observer.arguments("pageOrFirst", i -> i.atLeast(page, 0, "page"))
            .observe(Level.INFO).isNotValid() ? 0 : page;
}
```

### 3. The result of an argument check is never ignored

After an argument is checked, an invalid value must not be used. The method decides that from the check's own
result, in one of these ways:

- it throws: `throwWhenInvalid(...)`;
- it filters: `validArguments(...)`, for the elements of a collection or stream;
- it branches: `isNotValid()`, `whenValid(...).otherwise(...)`, `whenNotValid(...).otherwise(...)` or the violations.

A method that answers a value puts the valid answer first, with `whenValid(...)`. An endpoint that refuses puts the
refusal first, with `whenNotValid(...)`.

A check that ends in `observe(level)` alone is an error, even when the method handles the bad value with a test
of its own. The check and the handling are then written apart, and one can change without the other.

Script: `ARGUMENT_RESULT_IGNORED`. It reports the methods rule 1 and rule 2 pass.

```java
// wrong: the null is counted, then tested for again
observer.arguments("constructor", i -> i.notNull(elements, "elements")).observe(Level.WARN);
this.elements = elements == null ? List.of() : elements;

// right: the check's own result decides
this.elements = observer.arguments("constructor", i -> i.notNull(elements, "elements"))
        .observe(Level.WARN)
        .whenValid(() -> elements)
        .otherwise(() -> List.of());
```

### 4. Every argument is checked

A method that observes its arguments observes all of them, unless it is private (rule 1). An argument that may be null must be valid when it
is not null, so it is checked too, with an `...OrNull` constraint or `whenNotNull(...)`. `@Nullable` says only
that null is allowed; it does not replace the check.

```java
observer.arguments("describe", i -> i
        .notBlank(taxonName, "taxonName")
        .valueObjectOrNull(extras, "extras"))                                    // null, or a valid value object
        .throwWhenInvalid();
```

An argument needs no check, here and in rule 1, for one of three reasons.

**1. Someone else answers for it.**

- A framework supplies it: Spring when the app starts, an endpoint's `Model`, `HttpServletRequest`,
  `HttpServletResponse` or `RedirectAttributes`, or a callback the framework declares, such as a filter or a converter.
  What a callback reads out of its arguments is still checked.
- The base repository's `final` method checked it before it called one of the six hooks `AbstractEntityRepository`
  declares (`doGetByName`, `doGetByNameSet`, `doGetPage`, `doInsert`, `doUpdate`, `doSave`).
- So it is with the hooks of two more of our base classes (Pat, 2026-12-28): `doInsert`, `doUpdate` and `doSave` of
  `AbstractEntityCommand`, and `doExecute` of `Transaction`. `Transaction.execute` cannot be `final`, since Spring
  proxies it; the `NoProxiedBaseOverride` recipe reports a subclass that overrides it. The hooks of any other class check
  their arguments.
- The method only hands it, as it is, to a constructor of ours, `super(...)` and `this(...)` included. That constructor
  answers for it.
- The method only calls an overload of its own, hands it every argument as it is, and that overload checks them (Pat,
  2026-12-28). The metric has the same name either way. It may add arguments, and hand a varargs argument on as a list. If
  the overload has no body, the methods that implement it check them. If the overload checks nothing, both are findings.
- The method is a factory: it does nothing but return a new value whose type declares `invariants()`, and may tidy the
  argument when it is there, as long as it leaves a null for them to see (Pat, 2026-12-28). A null then makes an invalid
  value, and whoever uses the value checks it.
- So it is with a factory that a text tells which type to build (Pat, 2026-12-28). It looks the text up with `Enums.named`,
  answers null for one it does not know, and otherwise only hands its other arguments, as they are, to the `of` of a type
  that declares `invariants()`. Whoever asked checks the answer. A factory that does more is a finding.
- A constructor keeps it, as it is, in a type that declares `invariants()`. They judge it. A record's compact
  constructor may change a part that is there, as long as it leaves a null for them to see.

```java
// right: no check, since a null stays null and makes an invalid address
public static EmailAddress of(@Nullable String value) {
    return new EmailAddress(value == null ? null : value.strip().toLowerCase(Locale.ROOT));
}
```

```java
// right: no check, since an unknown rank answers null and a malformed slug makes an invalid name
static @Nullable ArachnidRankName read(@Nullable String rank, @Nullable String slug) {
    LinealRank linealRank = Enums.named(LinealRank.class, rank);
    if (!isArachnidRank(linealRank)) {
        return null;
    }
    return switch (linealRank) {
        case ORDER -> ArachnidOrderName.of(slug);
        ...
        case KINGDOM, PHYLUM, CLASS, SUBSPECIES -> null;
    };
}
```

```java
// right: the start that takes a retryDelay checks every argument, under the same metric names
static <T extends Observable> SnapshotCache<T> start(CacheName name, ..., List<Class<? extends DomainEvent>> refreshOn) {
    return start(name, ..., refreshOn, RETRY_DELAY);
}
```

**2. The method does not work on it.** It never reads it, only compares it to answer `true` or `false`, or is an
exception's constructor that only records it.

**3. No value of it is wrong.** The argument of `equals(Object)`, a primitive `boolean`, or a text looked up in a fixed
list by a method that answers empty or null for a text it does not know. Whoever asked checks the answer.

So is no value of an argument wrong in a yes/no question that has an answer for null: a `boolean` method that does nothing
but answer, and asks whether the argument is null before it reads it. A check there would count a failure where nothing
went wrong (Pat, 2026-12-28). A question that has no answer for null is a finding.

```java
// right: no check, since a missing id is simply not valid
static boolean isValid(@Nullable EntityId id) {
    return id != null && id.isValid();
}

// wrong: a missing host throws a NullPointerException that nothing counted
boolean covers(String host) {
    return host.equals(value) || host.endsWith("." + value);
}
```

Nor is null wrong for an argument declared `@Nullable` when null has an answer of its own, such as an empty text or list, a
default or null: the method returns it before it reads the argument for anything else (Pat, 2026-12-28). A text, a number, a
time or a constant of an enum then needs no check. A value of our own types does, with the `...OrNull` constraint of its
kind, since it may be there and invalid. So does a value the text is converted to. Putting something in a null's place and
working on that is no answer.

```java
// right: no check, since a missing text has no parts
static List<String> split(@Nullable String aggregated) {
    return aggregated == null ? List.of() : Arrays.asList(aggregated.split(SEPARATOR, -1));
}

// right: a missing uri has no label, and an invalid one is counted
public String label(@Nullable EolTermUri uri) {
    if (observer.arguments("label", i -> i.namedValueOrNull(uri, "uri")).observe(Level.WARN).isNotValid() || uri == null) {
        return "";
    }
    ...
}
```

Two checks count, here and in rule 1, though the method hands no `arguments(...)` call the argument itself:

- A private method checks it for its caller, through the `MethodObserver` the caller hands it (rule 2).
- The method converts a text or an uploaded file to a typed value, and checks that value with `arguments(...)`, under the
  argument's name. The value is still what the caller handed over, so it is no state. If the value is not checked, neither
  is the argument (Pat, 2026-12-28).

```java
// right: the check of subjectRef covers subject
String sharePhoto(@Nullable String subject, ...) {
    EntityRef subjectRef = subject == null ? null : refOf(subject);
    if (methodObserver.arguments(i -> i
            .valueObject(subjectRef, "subject"))
            .observe(Level.INFO)
            .isNotValid()) {
        return "redirect:" + withShareError(home);
    }
```

Two texts need no check of what they are read into (Pat, 2026-12-28):

- One the method answers null for when it cannot read it, as `NamedValues.read` does. Whoever asked checks the answer.
- One whose parse throws, when the catch counts it with `refused(...)` at `INFO`, under the argument's name, and carries on.
  A parsed JDK value such as an `Instant` has no rules left to check. If the catch does not count it so, the argument is
  a finding.

```java
// right: the catch counts capturedAt, and the sighting is observed now
try {
    observedOn = Instant.parse(capturedAt);
} catch (DateTimeParseException unparsable) {
    methodObserver.refused("capturedAt").observe(Level.INFO);
}
```

Reading a part of an argument, passing it to another method, searching by it, or putting something in a null's place is
working on it, so it is checked. So is keeping it in a class without `invariants()`, where nothing would judge it later.

What Spring supplies when the app starts: the arguments of a `@Bean` method, of the constructor of a class it registers
(`@Component`, `@Service`, `@Controller`, `@Configuration` and our own `@DomainService`), and of the constructor of a
class that only such code creates. The app does not start when one is missing. A `@ConfigurationProperties` class is
checked, since its values may be missing from the configuration, and so is any class that other code creates too, such as
a repository mock.

Script: `ARGUMENT_LEFT_OUT`, with the arguments in `leftOut`. It says only that no check reads the argument, not
whether the constraint is the right one.

### 5. An argument is checked with its own kind's constraint

A value of a framework kind knows whether it is valid, so its check asks it: `entityName`, `entityId`,
`identifier`, `namedValue`, `namedEntity`, `valueObject`, `readModel`, `criteria`, `request`, `domainEvent`, `aggregate`,
`behavioralCollection`, or the `...OrNull` form when null is allowed. `observable` is only for a value
whose type is none of these: on a
`NamedEntity` it runs the same check, but it does not say what the value is. `notNull` alone lets an invalid value
through.

An operation proceeds when the values it uses are present and valid, and does not fail because of an unrelated value on
the same object (Pat, 2026-12-23). So a method that needs only some of the object's rules picks them, with the same
constraint. Only the consumer knows what its process needs (rule 26), and an object that is wrong elsewhere may still
serve it. `only(...)` runs the rules it
names; `except(...)` runs all the others, for an object that is whole but for something known. The rules are the type's
own, named by method reference; a method does not write out a part's rules by hand. It picks every part it reads, and
every rule across parts that it relies on. A part the type allows to be null, and the method does not, is also checked
for being there: with `notNull`, or by asking the object a question that says so, as
`isTrue(neighbourhood, Neighbourhood::hasItsParts, "hasItsParts")` does.

A behavioral collection may hold invalid values, for the consumer to observe (rule 26). So its `withX(...)` that answers
a changed copy, as `SubZoneCollection.withReplaced` does, keeps an invalid argument and checks with `notNull` that it is
there. So does a `withX(...)` of the type that holds the collection, when it puts its argument into it, as
`Zone.withUpdatedSubZone` does.

A rule across parts is picked by the method that computes it. The type opens that method when a consumer needs it,
package-private by preference, and `public` only for a consumer in another package.

Script: `CONSTRAINT_TOO_WEAK`. It does not cover plain types such as `String`; rule 7 covers what a collection holds.
`PARTS_CHECKED_BY_HAND`, with the parts in `parts`, stands in its place where the method checks parts itself. For a
pick: `UNDECLARED_RULE`, with the names no rule has in `undeclared`, and `READS_UNPICKED_PART`, with the parts in
`unpicked`.

```java
// wrong: the placement's rules are written out again, and reported under another name
observer.arguments("anchorOf", i -> i
        .notNull(info, "info")
        .notNull(info, CladeInfo::placement, "placement"))
        .throwWhenInvalid();

// right: the method reads the placement alone, and a clade with a bad description still has an anchor
observer.arguments("anchorOf", i -> i
        .namedEntity(info, "info", only(CladeInfo::placement)))
        .throwWhenInvalid();
```

### 6. An argument is reported under its own name

The name given to the constraint is the argument's name, or starts with it and a dot for a part of it
(`password.length`). Otherwise the metric names something the method's signature does not. When the argument's
own name is the poor one (`a` for an account), the argument is renamed. A condition (`isTrue`, `isFalse`,
`isPresent`) is named for what it asserts.

Script: `REPORTED_UNDER_ANOTHER_NAME`.

```java
// wrong: an entity checked only for null, and reported under another name
observer.arguments("from", i -> i.notNull(a, "account")).throwWhenInvalid();

// right
observer.arguments("from", i -> i.namedEntity(account, "account")).throwWhenInvalid();
```

### 7. The elements of a collection are checked

When a collection, stream, map or `Optional` holds values of a framework kind, checking it for null, or for null
elements, is not enough. Each element is checked with its own kind's constraint (rule 5), in one of these ways:

- a constraint on the whole collection: `identifierSet`, `entityNameCollection`, `entityIdCollection`,
  `namedValueCollection`, `valueObjectCollection`, `observableCollection`. Each refuses a null collection and a null
  element, so it needs no `notNull` or `noNullElements` beside it;
- `entries(map, name, keyCheck, valueCheck)` for a map, with a check for its keys and one for its values. It refuses a
  null map, and counts a bad key or value below the map's name (`parentPages.rank`);
- a filter, when the rest is still useful without the bad element: `validArguments(...)`;
- a loop over it that checks each element with `arguments(...)`.

A method that filters the elements of a list inside an object checks the object for what it needs besides them, and the
list itself with `notNull`: picking the list's rule would refuse every element for one bad one. So does a method
that filters a behavioral collection it was given: `notNull` for the collection, then the filter (Pat, 2026-12-26).

When the method carries on with nothing if the collection is missing, one call does both:
`validArguments(refs, "refs", Level.WARN, (i, ref) -> i.valueObject(ref, "ref"))`. It counts a missing collection under
its own name and answers a stream of the valid elements, empty when there is no collection. `validState(...)` does the
same for a collection the method obtained itself. A method that throws, or answers something else than nothing, when the
collection is missing keeps its own check.

A Dbo's `toEntity` does not check the elements of the collections it is given. What is in the database flows out as it
is, and the consumer decides (rule 26). It counts a missing collection at `WARN` and reads it as empty (Pat, 2026-12-26).

The elements came from the caller, so they are checked as arguments. A loop that checks them with `state(...)` is
an error: its metric blames the method's own data.

Script: `ELEMENTS_NOT_CHECKED`. For a map it asks that the keys or the values are checked, not both. It passes a Dbo's
`toEntity`.

### 8. An argument is checked before it is used

The check comes first. A value used earlier in the method was used unchecked, even when that use allows for null.

A constructor that inherits its observer checks what it hands to `super(...)` right after that call (Pat, 2026-12-20): the
observer does not exist before it. Anything that works on the argument inside the call must cope with a bad one, as
`BehavioralMap.flatten` does with a null. A class with its own static observer checks first, since Java allows statements
before `super(...)`.

Script: `ARGUMENT_USED_BEFORE_CHECK`, with the lines in `usedAt`.

## Rules for state

State is what a method obtained from elsewhere or worked out as part of its process: what a query, a command, a
repository or an outside service returned, a changed copy, a new aggregate. An argument that is only converted or parsed,
such as `PersonsName.of(text)`, is still the argument: a bad one is the caller's mistake either way, so it is checked with
`arguments(...)` (rule 4). What is found with an argument is state (Pat, 2026-12-28).

Checking it makes sure a method has everything a call needs, present and valid, before it makes the call, so that a
failure we could have prevented never reaches a command or a repository. A refusal is a decision and a measurement is
a signal; neither is a check of state. Nor is a lookup that may come back empty, when the call does not depend on it.

### 9. A value is checked before a command or a repository is called with it

Every value of a framework kind a method passes to a command or a repository, to read or to write, is checked first
unless it is the method's own argument (rules 1 to 8), a constant or a field. The check's result decides whether the
call is made: `throwWhenInvalid(...)`, `isNotValid()`, or a `validState(...)` filter for the elements of a
collection. A check that ends in `observe(level)` alone prevents nothing.

An object defines its own invariants, so it is checked once, whole, with its own kind's constraint. That check covers
the parts read from it. It does not cover a copy made from it: `stored.withName(name)` is a new value.

Two kinds of value are checked already, and are not checked again (Pat, 2026-12-26):

- one that a private method of the same file hands back, when that method checked it;
- a collection built only from values that were checked, such as `Set.of(id)` or the names of the rows a
  `validState(...)` filter let through. One unchecked element in it, and the collection is checked.

A value handed whole to a command or a repository is checked whole: `only(...)` and `except(...)` (rule 5) do not cover
it. They cover a part they picked, read from the value and passed on its own. No script checks this yet.

No insert or update that we could know will fail is sent to the database (Pat, 2026-12-23). What would break one of its
constraints is found before the statement: an invalid value, a key already taken, a row to update that is not there, a
parent that does not exist. The database's constraints stay, for what a check cannot see, such as two writes at the same
moment. No script checks this yet.

A value read from a `SnapshotCache` needs no check: the cache checks each value when it builds it and refuses an invalid
one. A value from a `KeyedCache` does, and so does that its `key()` is the key asked for.

Script: `VALUE_NOT_CHECKED` and `VALUE_CHECK_IGNORED`, with the value, where it was made, the call and any check that
reads it.

```java
// wrong: the copy is written without being checked
zones.update(stored.withName(name));

// right
ZoneInfo renamed = stored.withName(name);
methodObserver.state(s -> s.namedEntity(renamed, "renamed")).throwWhenInvalid();
zones.update(renamed);
```

```java
// right: the private method checks the name, so its callers pass me.get() on
private static Optional<NaturalistName> signedIn(MethodObserver methodObserver, HttpServletRequest request) {
    Optional<NaturalistName> me = currentNaturalist(request);
    methodObserver.state(i -> i.isPresent(me, "signedIn")).observe(Level.INFO);
    return me.filter(methodObserver.validState(Level.WARN, (s, name) -> s.identifier(name, "me")));
}
```

### 10. The check asks the value whether it is valid

As for an argument (rule 5), the constraint is the one of the value's own kind. `notNull`, `isPresent` and `isTrue`
say that something is there, or that a condition holds, and let an invalid value through. An `...OrNull` constraint
fits only when the call allows null there.

Script: `VALUE_CONSTRAINT_TOO_WEAK`.

```java
// wrong: the photo is there, but nothing asked whether it is valid
methodObserver.state(s -> s.isPresent(found, "photoFound")).throwWhenInvalid();
photoStore.release(found.get().photo());

// right: both are asked before the call
methodObserver.state(s -> s.isPresent(found, "photoFound")).throwWhenInvalid();
ZonePhoto photo = found.get();
methodObserver.state(s -> s.namedEntity(photo, "photo")).throwWhenInvalid();
photoStore.release(photo.photo());
```

### 11. A part that may be null is checked before a call that needs it

An object is valid without the parts its invariants allow to be null, so the check of the whole does not say such a
part is there. Before it is passed to a command or a repository that does not allow null, the method makes sure it is
present: with a check, or by making the call only when it is. This holds for the parts of an argument too.

Script: `PART_MAY_BE_NULL`, with the part in `allowsNull`. It passes a call made inside `if (part != null)`. Any other
`if` before the call that names the part is in `nullTests`; whether it guards the call is for the agent to judge.

```java
// wrong: a valid request may correct nothing
sightings.getByName(request.correcting());

// right: the part is read once, so what was checked is what is passed
SightingId correcting = request.correcting();
methodObserver.state(s -> s.entityId(correcting, "correcting")).throwWhenInvalid();
sightings.getByName(correcting);
```

### 12. A value is reported under its own name

As for an argument (rule 6), the name given to the constraint is the name of the variable it reads, or starts with it
and a dot for a part of it (`consumed.consumedAt`). An argument converted to a variable keeps the argument's name (rule
4). When the reported name says more than the variable's, the variable
is renamed. A condition is named for what it asserts.

Script: `REPORTED_UNDER_ANOTHER_NAME`, with the variable in `reads` and the name in `reported`. It covers the checks of
values passed to a command or a repository (rule 9).

```java
// wrong: the metric names something the method does not have
methodObserver.state(s -> s.namedEntity(token, "verificationToken")).throwWhenInvalid();

// right: the better name is the variable's too
methodObserver.state(s -> s.namedEntity(verificationToken, "verificationToken")).throwWhenInvalid();
```

## Rules for exceptions

The maintainer reads no logs: a failure that is not counted is never learned of. So the method where an exception is
caught records it under its own name, as it does its arguments and its state.

A failure that stops the app from starting is left out of rules 13 and 16. It fails loudly, and an app that does not
start posts no metrics. That covers what leaves a method of a `@Configuration` class, or the constructor of a bean or
of a `@ConfigurationProperties` class. A catch there that does not throw is not left out: the app starts, and nothing
else would tell of the failure.

### 13. Every catch records what it caught

A `catch` records its exception itself, in one of two ways:

- `noticeError(name, e, Handling.X)`, with the exception it caught;
- `refused(name)` with its result observed, when the catch turns the failure into a decision.

It does so even when the code that threw the exception has recorded it: the catch does not rely on that, and its own
count says where the failure was handled. A helper that records it does so under another method's name, or through a
`MethodObserver` it was handed, so the catch counts as unobserved.

Script: `CATCH_NOT_OBSERVED`, and `CATCH_OBSERVED_ELSEWHERE` with the helper in `through`.

```java
// wrong: the page says no, and nothing says this page did
} catch (DuplicateEmailException alreadyRegistered) {
    return reRender(model, request, "That email is already registered", email);
}

// right
} catch (DuplicateEmailException alreadyRegistered) {
    methodObserver.refused("emailAvailable").observe(Level.INFO);
    return reRender(model, request, "That email is already registered", email);
}
```

### 14. The handling says how the catch ends

The `Handling` a catch gives is what it goes on to do: `SWALLOWED` when it carries on, `RETHROWN` when it throws the
exception it caught, `WRAPPED` when it throws a new one. A catch that can end in more than one way records each, with
its own `noticeError(...)` or, for a decision, `refused(...)`.

A new exception is handed the caught one as its cause. The metric reads the database's error code from the chain of
causes, so a catch further up that records an exception without its cause has lost it.

Script: `HANDLING_DOES_NOT_MATCH`, `ENDING_NOT_RECORDED`, `CAUSE_DROPPED`.

```java
// wrong: the database's reason is lost to every catch that comes after
methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
throw new PrimaryKeyConstraintException(entity);

// right
methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
throw new PrimaryKeyConstraintException(entity, e);
```

### 15. The name says which call failed

The name given to `noticeError(...)` is the call that failed: its kind, then what it does (`sqlInsert`, `fileRead`,
`jsonParse`). It is recorded under the method that holds the catch, `constructor` for a constructor. Two failures of
one method that need telling apart have two names. The catches of one `try` share theirs: the metric also carries the
exception's type.

Script: `RECORDED_UNDER_ANOTHER_METHOD`, `SAME_NAME_FOR_ANOTHER_TRY`, and `NAME_UNLIKE_THE_CALL` with the code in
`tried`. The last only says that the two have no word in common: `jsonParse` for `readTree` is right, and the agent
passes it.

```java
// wrong: one name, two different failures
methodObserver.noticeError("photoVisibility", e, Handling.RETHROWN);   // nothing was changed
methodObserver.noticeError("photoVisibility", e, Handling.SWALLOWED);  // shared, without its photos

// right
methodObserver.noticeError("photosHide", e, Handling.RETHROWN);
methodObserver.noticeError("photosShow", e, Handling.SWALLOWED);
```

### 16. An exception is thrown by the check that failed

Outside a catch, a method throws through an observation: `throwWhenInvalid(...)`, with a supplier when the caller needs
its own type of exception. The check and the throw are then one thing, and the failure is always counted. A `throw` or
an `orElseThrow(...)` of its own is counted by nothing, or by a check beside it that can change without it.

Script: `THROW_NOT_OBSERVED`. `checkedAt` gives the lines of the checks before it in the method: one of them may
already rule the throw out, as for an `orElseThrow()` after `isPresent`. That is for the agent to judge.

```java
// wrong: the check only counts, and the throw beside it stands alone
methodObserver.state(s -> s.isPresent(existing, "naturalistExists")).observe(Level.WARN);
Naturalist naturalist = existing.orElseThrow(() -> new EntityNotFoundException(name));

// right
methodObserver.state(s -> s.isPresent(existing, "naturalistExists"))
        .throwWhenInvalid(() -> new EntityNotFoundException(name));
```

## Rules for null checks

### 17. `Objects.requireNonNull` is not used

It throws without recording anything. Where it is used says what replaces it:

- **in a constructor that only startup code calls** (rule 4): nothing. Spring never injects a missing bean: it names the
  bean on the console and the app does not start. The check repeats that for every dependency of every class.
- **anywhere else:** an observation, `arguments(...)` for an argument and `state(...)` for a value the method obtained.
  A record is not checked in its constructor; its `invariants()` declare that the part is there.

Script: `NULL_CHECK_AT_STARTUP` and `NULL_CHECK_NOT_OBSERVED`, with the value in `checks`.

```java
// wrong: Spring has already made sure of it
ZoneCommandImpl(ZoneInfoRepository zones) {
    this.zones = Objects.requireNonNull(zones, "zones must not be null");
}

// right
ZoneCommandImpl(ZoneInfoRepository zones) {
    this.zones = zones;
}
```

## Rules for records

Rules 5 and 9 check an object whole and trust that to cover its parts. It covers only what the object declares.

### 18. A record declares what makes it valid

A record that other code is handed is of a framework kind (`ValueObject`, `ReadModel`, `Criteria`, `Request`, `Entity`, ...)
and declares `invariants()`, or is a named value with its `isValid()`. Without either, nothing can ask it whether it is valid.

Script: `NO_INVARIANTS`. It leaves out the records nobody else is handed: a private record, which only its own class can
use, as only its own class can call a private method (rule 1), and a record of a console module, which only its own
templates see. The agent passes a result handed back to startup or tooling code, and a name whose
every value is a literal in the code (`SecretName`).

### 19. The invariants cover every part

Each part is read by the record's `invariants()`. A part that must be there is checked for that. One that may be null
is checked when it is not null, if there is anything it could then get wrong. Nothing is wrong with free text, such as a
note, or with a constant of an enum.

Script: `PART_NOT_COVERED`, with `mayBeNull`. It leaves out a nullable `String` and a nullable enum. The agent passes any
other nullable part whose every value is fine, such as a date, and an absent-means-false flag a domain's `CLAUDE.md` defines.

```java
// wrong: every SunExposure is valid, even one with no category
public Consumer<? extends Constraints> invariants() {
    return i -> { };
}

// right
public Consumer<? extends Constraints> invariants() {
    return i -> i.notNull(category, "category").inRange(estimatedDailyHours, 0, 24, "estimatedDailyHours");
}
```

### 20. A part is checked with its own kind's constraint

As for an argument (rules 5 and 7): a part of a framework kind, or the elements of a collection that holds one, are
asked whether they are valid. `notNull` and `noNullElements` do not ask.

Script: `PART_CONSTRAINT_TOO_WEAK`, with the constraints it found in `checkedWith`. It does not look inside a method of
the record's own that a constraint calls (`isTrue(validParents(), "parents")`).

## Rules the agent judges

No script covers these. The agent applies them to the lines a change added or edited.

### 21. The level says who has to act

| Level | Means |
|---|---|
| `ERROR` | An exception was thrown, by `throwWhenInvalid()` or recorded by `noticeError`. A call site never passes it to `observe(...)`. A refusal under load (`withinBudget`, `decodable`) is one too: alerts tell those apart by name. |
| `WARN` | Something on our side is wrong and the code carries on: a stored row that fails its invariants, a value our own code handed over. |
| `INFO` | A signal nobody has to act on: what a caller sent or asked for that we lack, outside data that is fine as it is. |

Once an edge has checked a value, a component behind it that finds the value invalid was handed it by our own code: `WARN`.
Where a framework takes a refusal as an exception (`UserDetailsService`), it is `throwWhenInvalid(level, ...)` at the level
`observe` would use.

### 22. A refusal names every rule it broke

The method that applies a business rule records the refusal, even when a caller catches and translates it. All the rules
of an operation are checked in one chain, so that the exception names each one broken. Over child rows it may refuse on the
first. A decision already made is `refused(name)`, never `isTrue(false, name)`. An exception of its own type that must
carry the violations is built with `throwWhenInvalid(BiFunction)`.

### 23. Invariants state the domain's rules

Not only that the parts are there (rule 19), but what the domain would call wrong, across parts too. A rule a change adds
to a command about an entity's field is declared by the entity as well, with the same limit.

A constraint that can never fail because the same code guarantees it counts nothing, and is a finding. One that cannot
fail only because other code keeps a contract today is a guard: it is kept, and named for the contract. Under
`MonitoringMode.ALWAYS`, one inside a restricted branch counts every use of the branch, on purpose.

### 24. An edge refuses bad input and records it

An edge is a controller or a message listener. It checks what it was sent with `arguments(...)` and what it looked up with
`state(...)`, at `INFO`, and answers instead of throwing: a request for one thing is told it was invalid, a request for a
list gets what is possible. It checks as early and as cheaply as it can, parameters before the body and reading before
decoding, and leaves to the command what only the command can tell. A slug is bound as its typed name. An image is
refused with `422` and decoded only in the store.

An inbound Jackson error stays at the edge. A deserializer of ours checks what it reads as arguments: a token of the
wrong shape is refused, a value it does not know is counted at `WARN` and answered null.

Every edge has a backstop that records each exception that reaches it and answers a defined response
(`ConsoleErrorController` for the web). A count there is a defect to fix at its source.

An edge behind a challenge counts the form first and answers it after the challenge, so an unverified browser learns
nothing about what it sent (ADR-027), as `POST /register` and `POST /reset/request` do.

### 25. A type that carries a value never throws when it is built

Records and value types hold what they are given, and their `invariants()` judge it. A lookup from a string answers null for
a value it does not know: `Enums.named`, never `valueOf`, and no made-up `UNRECOGNISED`. The one exception is `SecretName`, a deployment
contract fixed in code (ADR-028).

### 26. The consumer decides

A method that only hands a value on does not judge it; the one that needs it does. So a repository returns what it read,
and a Dbo's `toEntity` throws on nothing but a value with no entity to build: it observes its own row at `WARN`, which is
how bad data already stored is found. A missing collection argument is read as empty (rule 7). A read whose stored structure leaves no correct answer, such as a parent cycle,
throws. A command that only carries a stored row along leaves an invalid one out with `validState(Level.WARN, ...)`.
A page that shows a record's parts separately checks them separately, and every rule that spans them.

A failure that would recur on every retry may be cached as an empty answer, recorded once where it happens. A failed
cleanup is recorded too: files left behind fill the disk. A reply to our own call that does not parse is a failure of the
dependency, not a refusal.

### 27. The metrics path degrades

The metrics page must answer when what it is given is wrong. `com.naturalist.observability.metrics`,
`adapters/metrics-prometheus` and `com.naturalist.console.metrics` check with `observe(Level.WARN)`, branch on the
result (rule 3), and answer the degraded form: unanswered, empty or `(none)`. Only startup wiring may throw.

### 28. How a check is written

- `arguments(...)` checks what the caller handed over, converted or parsed or as it is; `state(...)` checks what the
  method obtained from elsewhere or worked out in its process (see "Rules for state").
- Checks made at one point are one chain, one constraint to a line. They are split when a later one needs what an earlier
  one guarantees, or when their failures lead to different answers.
- A method that observes once calls the `Observer` directly; one that observes more creates one `MethodObserver`.
- The fields and variables are named `observer` and `methodObserver`. Rule 29 says where the `Observer` is made.
- `atLeast`, `atMost`, `greaterThan` and `inRange`, never `isTrue(x >= n, ...)`. No `notNull` beside a constraint that
  already fails on null. Inside `invariants()`, the value itself (`notNull(bar, "bar")`).
- A `catch` calls `noticeError` once for each way it ends, and does not pair it with a constraint for the same exception.
- An argument or a record's part is a wrapper (`Integer`, `Boolean`), so that a missing value arrives as null. A primitive
  is right where null is impossible: a mapper method, a view record, a flag whose absence means false.
- No logging, except in a port whose whole job is the log (`LoggingEmailSender`). Only `Metric` touches Micrometer.
- `accounts-core`, authentication, registration, password reset, `SmtpEmailSender` and `TurnstileChallengeVerifier`
  observe in `MonitoringMode.ALWAYS`: their valid counts are the baseline for an attack. Everything else keeps the default.
- A test asserts a count only when nothing else shows the behaviour, and reads it through `ObserverCounts`. A missing
  metric test is never a finding.

## Rules for the `Observer` itself

### 29. An `Observer` is made once, in a field

`Observer.forClass(...)` fills a field. It is never called in a method, also not when only one method observes (Pat,
2026-12-28). A method that observes more than once makes its `MethodObserver` from the field (rule 28).

- A class that names itself holds it in a `private static final` field.
- An interface holds it in a constant, which is `static final` without saying so. It is public, since an interface has no
  private fields.
- An abstract base that observes for its subclasses holds `Observer.forClass(getClass())` in a `final` instance field.

```java
// wrong: a new Observer at every call
static @Nullable Bioregion of(String slug) {
    MethodObserver methodObserver = Observer.forClass(Bioregion.class).forMethod("of");

// right
public sealed interface Bioregion permits ... {

    Observer observer = Observer.forClass(Bioregion.class);

    static @Nullable Bioregion of(String slug) {
        MethodObserver methodObserver = observer.forMethod("of");
```

Script: `OBSERVER_MADE_IN_A_METHOD`. The recipe `ObserverFieldStaticFinal`, part of `EnforceArchitecture`, checks that the
field is `static final`.

## Findings the agent passes

Pat ruled on these; a script still lists them.

- `Enums.named`, and the readers that take a null on purpose: `NamedValues.value`, `NamedValues.read`,
  `InsectRankName.read`, `PlantRankName.read`.
- For now (Pat, 2026-12-26), the three catches of an `InvocationTargetException` that record and pass on its cause (14):
  `NamedValues.read`, `EcologyRecordingJournalCommand.recording`, `EcologyRecordingJournalQuery.recording`. This covers
  no other catch: whether these should use reflection at all is still open.
- `InsectTreeBuilder.forSpecies` (5), under rule 26 (Pat, 2026-12-26): it builds the rank rows of the species page, and a
  bad value in a rank that the rows do not use must not cost the page.
- `SnapshotCache.rebuild` and `SecretProvider.require` (29), which make their `Observer` in the method (Pat, 2026-12-28).
  Each observes for a class known only at run time, the cache's owner and the class that implements the port, and its
  metrics must keep naming that class. This covers no other call.
- `OnlineSource.year` (19), which has no limit (Pat, 2026-12-29): the year is what the source gives, and nothing in the
  project says which years are wrong.

## Meters that are not checks

- `naturalist.catalog.search.miss`: a search that found nothing, tagged with its query, which `SearchMisses` bounds. A new
  meter that tags what a visitor typed needs the same bounds.
- `eol.hierarchy.release.*`: what EOL has published. An alert on one asks for an import, not a fix.

## Reviewing a change

`--base <commit or branch>` reports only the findings in methods that changed since the checkout left that commit,
uncommitted and untracked files included. A change to a method's comment or annotations counts; a file only moved
does not. A finding that a change causes in a method it did not touch, such as a type that became a `ValueObject`,
appears only in a run over the whole checkout, without `--base` or paths.

A finding belongs to the change when the change added or edited the lines at fault, or caused it elsewhere; the author
fixes those. Any other is existing code: it goes to Pat, and is never fixed in the same change, so that a small change stays
a small diff.

The build enforces some of this before any review, through the `EnforceArchitecture` recipes: `NoUnobservedThrow`,
`NoticeNameNamesTheCall`, `ObserverMethodName`, `ObserverVariableName`, `ObserverFieldStaticFinal`, `RefusedDecision`,
`ObserveAndFilter`, `TypedPathVariable` and `NullSafeValue`.

## Scope

Every class under `src/main`, the repository mocks, test contexts and `-mock` modules included. Left out:

- classes that contain JUnit tests;
- test tooling: `framework-test`, `persistence-test`, `observation-test`, `spring-console-test`,
  `spring-test-data`;
- tools run by hand or before the app starts: `test-db-seeder`, `eol-importer`;
- build tooling: `naturalist-rewrite`;
- the classes that do the observing, which cannot check their own arguments without calling themselves:
  `Observer`, `MethodObserver`, `Constraints`, `ConstraintCollection`, `ConstraintSet` (Pat, 2026-12-28), `Rule`,
  `Rules`, `InvariantObservation`, `Metric` and everything in `com.naturalist.observability.constraints`. The rest of
  `com.naturalist.observability`, such as `metrics`, follows the rules.

## What the scripts cannot see

Methods of anonymous classes and of classes declared inside a method. Each run lists the ones it met under
`cannotSee`.

For rule 4:

- the arguments of a record's compact constructor, whose methods are listed under `cannotSee.compactConstructors`;
- a text whose value is found with a query, command or repository, or checked in a way the script does not follow, is
  reported as left out. So is one whose parse throws, unless the catch counts it under the argument's name (rule 4).

For rule 7: an element type that has type arguments or a wildcard of its own (`List<Assignment<?, ID>>`), and the
collections listed under `cannotSee.elementsNotRead`, whose signatures the engine's answers did not line up with.

For rules 9 to 12:

- a part that may be null is found only on a record, by `@Nullable` on the component or an `...OrNull` constraint in
  its invariants, and not when it is passed inside a new object (`new ImageMetadata(request.location(), ...)`);
- a checked value that reaches the call in a way the script does not follow is reported: one from a method that computes
  it from the parts of an argument (`info.placement().nodes()`), or a collection another method filled;
- a value handed on through a lambda (`updated -> commands.update(updated)`) is reported where the lambda makes the
  call, though the method that runs the lambda may check it;
- values of plain types (`String`, `Instant`) are only counted, as `plainValues`;
- the values listed under `cannotSee.valuesNotPlaced`, which the engine traced to another file or to no method.
- the name of a check that reads an expression rather than a variable, or whose name is put together when it runs.
- for a part, what its object was itself read from, when the object's declaration has its value on the next line.

For rules 13 to 16:

- an exception recorded inside a lambda the catch creates is not seen, so the catch is reported;
- a catch with several ways out is compared as a whole: two paths that end alike, only one of them recorded, pass;
- a cause handed on through a local variable or a helper is reported as dropped;
- a name that shares a word with the code tried passes, even when that word is not the call's.
- an exception a called method throws is that method's to record when it is ours, and is not seen when it is a
  library's (`Integer.parseInt`, `Objects.requireNonNull`), until something catches it;
- a lambda made in startup code runs later, but a failure in one is left out with the rest of that code.

For rules 4 and 17: a class is taken as created only at startup when every place that creates it, followed back, is
startup code. One created more than 50 times in a file, in a field, or through a factory method of its own that nothing
is seen to call, is taken as created at any time, so it is reported.

For rule 19: a nullable `String` that has a form of its own, such as a web address or a slug, or a length its table
limits. It is left out with the free text, so whoever adds one checks it.

For rules 18 to 20: a record declared inside a method, listed under `cannotSee.recordsInsideMethods`, and classes that are
not records.

## Old rule ids

| Before | Now | Before | Now | Before | Now |
|---|---|---|---|---|---|
| J1 | 13, 16 | B1 | 24 | M6, M7, M8 | 28 |
| J2 | 22 | B2 | 24 | M9, M10 | 28 |
| J3 | 13, 14, 15 | B3 | 24 | M11 | 28 |
| J4 | 9, 26 | C1 | 25, 27 | M12 | 22 |
| J5 | 18, 19, 23 | M1 | 3, 24 | M13 | 2, 28 |
| J6 | 6, 12, 15 | M2, M3 | 28 | M14 | 5, 7, 10, 20 |
| J7 | 1, 4 | M4 | 2, 28 | M15, M16, M17 | 28 |
| P1, P8 | Why we observe | M5 | 17 | P2, P5 | 13 |
| P3, P7 | 24 | P4 | 22 | P6 | 25, 26 |

Four things changed with the numbers. Only a private method is handed a `MethodObserver` (2). A check whose result is ignored is an error (3). A catch records what it caught even when the thrower did
(13). `Objects.requireNonNull` is gone from constructors (17).
