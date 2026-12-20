# Observability standards (next)

Draft, written one rule at a time alongside the scripts in `tooling/observability-review`. It replaces
`docs/observability-standards.md` when the scripts replace the `observability-reviewer` agent's procedure.
Until then the existing document still governs the code.

Each script stands on its own: `argument_observations.py` covers rules 1 to 8, `state_observations.py` rules 9 to 12,
`exception_observations.py` rules 13 to 16, `null_checks.py` rule 17.
A script asserts that observing is applied the same way everywhere; the agent that runs it judges each finding.

## What the metrics are for

We ask whether a metric exists in a time frame, not how high its count is. So:

- a metric's name must say which method the failure happened in;
- two methods that each record the same failure are not a problem.

Each method stands on its own, so it can be moved, reused or given a new caller without losing its
checks or changing what its metrics mean.

## Rules for arguments

### 1. A method observes its own arguments

Every method that has arguments observes them, whatever its visibility. A private method does not rely on
its callers to have checked or filtered what they pass: a later caller may not.

The observation is a call in the method's own body to `arguments(...)`, or to `validArguments(...)` for the
elements of a collection or stream, on either:

- the class's `Observer`, naming this method; or
- a `MethodObserver` this method created with `observer.forMethod("thisMethod")`.

Script: `ARGUMENTS_NOT_OBSERVED`.

### 2. A `MethodObserver` is never shared

A `MethodObserver` keeps the class and method name it was created with, so a check made through a borrowed
one is recorded under another method's name. A method that takes a `MethodObserver` as an argument is an
error, and its arguments count as unobserved whatever it does with it. So do those of a method that observes
them through a `MethodObserver` it did not create, such as one held in a field.

Script: `TAKES_METHOD_OBSERVER`, `SHARED_METHOD_OBSERVER`.

```java
// wrong: a bad page is recorded under the caller's name
private static int pageOrFirst(MethodObserver methodObserver, Integer page) {
    return methodObserver.arguments(i -> i.atLeast(page, 0, "page"))
            .observe(Level.INFO).isNotValid() ? 0 : page;
}

// right: it is recorded under pageOrFirst
private int pageOrFirst(Integer page) {
    return observer.arguments("pageOrFirst", i -> i.atLeast(page, 0, "page"))
            .observe(Level.INFO).isNotValid() ? 0 : page;
}
```

### 3. The result of an argument check is never ignored

After an argument is checked, an invalid value must not be used. The method decides that from the check's own
result, in one of these ways:

- it throws: `throwWhenInvalid(...)`;
- it filters: `validArguments(...)`, for the elements of a collection or stream;
- it branches: `isNotValid()`, `whenValid(...)`, `whenNotValid(...)` or the violations.

A check that ends in `observe(level)` alone is an error, even when the method handles the bad value with a test
of its own. The check and the handling are then written apart, and one can change without the other.

Script: `ARGUMENT_RESULT_IGNORED`. It reports the methods rule 1 and rule 2 pass.

```java
// wrong: the null is counted, then tested for again
observer.arguments("constructor", i -> i.notNull(elements, "elements")).observe(Level.WARN);
this.elements = elements == null ? List.of() : elements;

// right: the check's own result decides
this.elements = observer.arguments("constructor", i -> i.notNull(elements, "elements"))
        .observe(Level.WARN).isNotValid() ? List.of() : elements;
```

### 4. Every argument is checked

A method that observes its arguments observes all of them. An argument that may be null must be valid when it
is not null, so it is checked too, with an `...OrNull` constraint or `whenNotNull(...)`. `@Nullable` says only
that null is allowed; it does not replace the check.

```java
observer.arguments("describe", i -> i
        .notBlank(taxonName, "taxonName")
        .valueObjectOrNull(extras, "extras"))                                    // null, or a valid value object
        .throwWhenInvalid();
```

Two exceptions, here and in rule 1, for arguments Spring itself supplies:

- **to an endpoint:** a `Model`, `HttpServletRequest`, `HttpServletResponse` or `RedirectAttributes` of a method
  annotated with a request mapping or `@ExceptionHandler`. A helper the endpoint passes one to checks it like any
  other argument.
- **when the app starts:** the arguments of a `@Bean` method, of the constructor Spring calls on a class it registers
  (`@Component`, `@Service`, `@Controller`, `@Configuration` and our own `@DomainService`), and of the constructor of a
  class that only such code creates, such as a factory made in a query's constructor. The app does not start when one
  is missing. Not excepted: a `@ConfigurationProperties` class, whose values may be missing from the configuration, and
  any class that other code creates too, such as a repository mock.

Script: `ARGUMENT_LEFT_OUT`, with the arguments in `leftOut`. It says only that no check reads the argument, not
whether the constraint is the right one.

### 5. An argument is checked with its own kind's constraint

A value of a framework kind knows whether it is valid, so its check asks it: `entityName`, `entityId`,
`identifier`, `namedValue`, `namedEntity`, `valueObject`, `readModel`, `aggregate`, `behavioralCollection`,
`observable`, or the `...OrNull` form when null is allowed. `notNull` alone lets an invalid value through.

Script: `CONSTRAINT_TOO_WEAK`. It does not cover plain types such as `String`; rule 7 covers what a collection holds.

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

- a constraint on the whole collection: `identifierSet`, `entityNameCollection`, `valueObjectCollection`,
  `observableCollection`;
- a filter, when the rest is still useful without the bad element: `validArguments(...)`;
- a loop over it that checks each element with `arguments(...)`.

The elements came from the caller, so they are checked as arguments. A loop that checks them with `state(...)` is
an error: its metric blames the method's own data.

Script: `ELEMENTS_NOT_CHECKED`. For a map it asks that the keys or the values are checked, not both.

### 8. An argument is checked before it is used

The check comes first. A value used earlier in the method was used unchecked, even when that use allows for null.

Script: `ARGUMENT_USED_BEFORE_CHECK`, with the lines in `usedAt`.

## Rules for state

State is what a method has obtained or built for itself: what another method returned, a copy, a new object.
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

Script: `PART_MAY_BE_NULL`, with the part in `allowsNull` and the `if` statements before the call that name it in
`nullTests`. It reports both cases; whether the test guards the call is for the agent to judge.

```java
// wrong: a valid request may correct nothing
sightings.getByName(request.correcting());

// right
methodObserver.state(s -> s.entityId(request.correcting(), "correcting")).throwWhenInvalid();
sightings.getByName(request.correcting());
```

### 12. A value is reported under its own name

As for an argument (rule 6), the name given to the constraint is the name of the variable it reads, or starts with it
and a dot for a part of it (`consumed.consumedAt`). When the reported name says more than the variable's, the variable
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
`MethodObserver` it was handed (rule 2), so the catch counts as unobserved.

Script: `CATCH_NOT_OBSERVED`, and `CATCH_OBSERVED_ELSEWHERE` with the helper in `through`.

```java
// wrong: the page says no, and nothing says this page did
} catch (DuplicateEmailException alreadyRegistered) {
    return reRender(model, request, "That email is already registered", email);
}

// right
} catch (DuplicateEmailException alreadyRegistered) {
    methodObserver.refused("emailAvailable").observe(Level.WARN);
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

## Reviewing a change

`--base <commit or branch>` reports only the findings in methods that changed since the checkout left that commit,
uncommitted and untracked files included. A change to a method's comment or annotations counts; a file only moved
does not. A finding that a change causes in a method it did not touch, such as a type that became a `ValueObject`,
appears only in a run without `--base`.

## Scope

Every class under `src/main`, the repository mocks, test contexts and `-mock` modules included. Left out:

- classes that contain JUnit tests;
- test tooling: `framework-test`, `persistence-test`, `observation-test`, `spring-console-test`,
  `spring-test-data`;
- tools run by hand or before the app starts: `test-db-seeder`, `eol-importer`;
- build tooling: `naturalist-rewrite`;
- the classes that do the observing, which cannot check their own arguments without calling themselves:
  `Observer`, `MethodObserver`, `Constraints`, `InvariantObservation`, `Metric` and everything in
  `com.naturalist.observability.constraints`. The rest of `com.naturalist.observability`, such as
  `metrics`, follows the rules.

## What the scripts cannot see

Methods of anonymous classes and of classes declared inside a method. Each run lists the ones it met under
`cannotSee`.

For rule 4, two more: the arguments of a record's compact constructor, whose methods are listed under
`cannotSee.compactConstructors`, and an argument checked only through a copy in a local variable or a helper, which
is reported as left out.

For rule 7: an element type that has type arguments or a wildcard of its own (`List<Assignment<?, ID>>`), and the
collections listed under `cannotSee.elementsNotRead`, whose signatures the engine's answers did not line up with.

For rules 9 to 12:

- a part that may be null is found only on a record, by `@Nullable` on the component or an `...OrNull` constraint in
  its invariants, and not when it is passed inside a new object (`new ImageMetadata(request.location(), ...)`);
- a collection filled in a loop is reported even when each element was checked before it was added;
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
