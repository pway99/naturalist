# Old kernel rows (P1, I3/P4, I9, I10, I6/I8, L3b): design memo

**Status:** decided 2026-11-29; L3b built (option A: `Naturalist`, `Account`, `EmailVerificationToken`, `UsageAlert`). The other rows are already
settled.
**Source:** the rows in the obs-review coordinator notes (2026-11-27), and follow-ups D18.

## Summary: five of the six rows are already settled

When I read the code today, I found that most of these rows were decided or built after the notes
were written, and the notes were never updated. Only L3b needs a decision.

| Row | Original question | State on main today |
|---|---|---|
| **P1** `uuidOrNull` | About 18 Dbos parse stored ids with `UUID.fromString`, which throws uncounted. | **Done.** Dbos read ids through `NamedValues.read(<Id>.class, text)`, which answers null for text that is not a UUID. Recipe `NoUuidParseInDbo` is in `EnforceArchitecture` (db81e4e5). No `UUID.fromString` remains in any Dbo. A separate `uuidOrNull` is not needed. |
| **I3 / P4** `noNullElements` + `HabitatProfile` | `HabitatProfile.invariants` should require at least one zone and refuse null members. Plants spelled a null-element check out three times. | **Done** (2d7cb328). `Constraints.noNullElements(collection, name)` exists, and `HabitatProfile.invariants` is `notEmpty(zones)`, `noNullElements(zones)`, `noNullElements(layers)`. |
| **I9** mapper primitives | Does M16 apply to bodiless MyBatis mapper parameters? | **Decided** (L4 + I9): exempt. The sentence is in the M16 row. |
| **I10** test-double scope | Are main-shipped test doubles and test contexts in J1/J7 scope? | **Decided** (L5 + I10, "hold everything"): yes, all of `src/main`. Pat later narrowed `kernels/framework-test`, which throws and need not count (standards, "Rules" preamble, 2026-11-28). |
| **I6 / I8** J7 protected-hook exemption | `Transaction.execute` and `TestEntitySource.save` cannot be `final` (CGLIB), so the exemption's "final base" premise fails. | **Done.** J7 is widened ("where a proxy must override it ... an enforcement rule keeps the guarantee"). Recipe `NoProxiedBaseOverride` is in `EnforceArchitecture`, and it matches both methods. |
| **L3b** width sync | Entities declare column widths too, so a recipe should keep entity and Dbo widths in step. | **Open.** Covered below. |

**Recommendation for the first five:** mark them settled in the coordinator notes and in the
follow-ups list. No code is needed.

## L3b: column widths in three places

### Problem

A column width is written down in up to three places, and nothing ties them together:

1. the DDL (`varchar(100)` in `domains/<d>/<d>-repository-rdbms/src/main/resources/schema/*.sql`,
   about 180 sized columns);
2. the Dbo's `invariants()` (`maxLength(givenName, 100, "givenName")`). There are 156 literal
   widths and 3 that use a constant;
3. since the J4 ruling that `Dbo.from` observes the entity rather than the Dbo, some **entities**
   declare the width too. `Naturalist.givenName` repeats the Dbo's literal 100, so a 101-character
   name is refused before it reaches SQL. Only 5 entity sites exist so far, and more will come as
   each domain's `from` is fixed.

If they drift, the entity check passes, the Dbo check is skipped (it no longer runs in `from`),
and Postgres refuses the insert as an uncounted SQL error, or one counted only as a generic
`sqlInsert`.

### Constraints

- **J5:** a rule about a field lives with the entity, and "the command uses the same constant".
  The rule already says the entity owns the limit.
- **DAG:** a Dbo (repository-rdbms) may depend on its own api, so it can read the entity's
  constant. The api cannot see the Dbo or the DDL.
- **Simplicity:** prefer one source over a tool that keeps three copies in step.

### Options

**A. The entity publishes the constant, and the Dbo uses it (recommended).** For example, add
`public static final Integer MAX_GIVEN_NAME_LENGTH = 100;` on `Naturalist`, use it in both
`Naturalist.invariants()` and `NaturalistDbo.invariants()`. `Account.MAX_PASSWORD_HASH_LENGTH`
already follows this pattern. The two Java copies become one, by construction. The DDL stays a
literal, and the repository's `*RdbmsIT` already writes a maximum-length value per column, or can
(one contract test per width: "a value at the entity's maximum inserts"). This needs no recipe.
Convert per domain, when its `Dbo.from` is fixed (known gap "Dbos re-check what they built").

**B. A rewrite recipe that compares literals.** It matches `maxLength(field, N)` in `XDbo` against
`maxLength(field, M)` in `X` by field name, and marks the sites where N differs from M. **Against:**
the match is heuristic (Dbo field names are not always entity field names), it still leaves two
copies, and it is a tool written to police duplication that option A removes.

**C. A test that compares the Dbo to the DDL.** An IT reads `information_schema.columns` and
checks each Dbo `maxLength` against it. **For:** it catches drift against the DDL, which A does
not. **Against:** it needs reflection over constraint graphs plus the standing DB, which is a lot
of machinery for a drift that A's contract test (insert a value at the maximum length) already
catches.

### Recommendation

**Option A.** The constants live on the entity, and the Dbos reference them. A per-column "value
at the maximum length inserts" check in the rdbms contract tests covers the DDL. Drop the
width-sync recipe idea. Do it domain by domain, together with the `Dbo.from` sweep (follow-ups
C10), so that it adds no extra pass over the code.

## Open questions for Pat

1. Do you agree that P1, I3/P4, I9, I10 and I6/I8 are closed, so the coordinator can strike them?
2. L3b: should the constants go on the entity (A), or do you still want a recipe (B)? With A, is
   a max-length insert per column in the rdbms contract tests the DDL guard you want, or is that
   more test than the risk deserves?
3. Should Integer constants follow `Account.MAX_PASSWORD_HASH_LENGTH`'s `Integer` (M16), or should
   they be `int`? A constant is never "missing", but M16 is worded for parameters and components
   only.

## Decisions (Pat, 2026-11-29)

- P1, I3/P4, I9, I10 and I6/I8 are settled; struck from the follow-ups.
- **L3b: option A.** The entity publishes each width as an `Integer` constant (following
  `Account.MAX_PASSWORD_HASH_LENGTH`); the entity's `invariants()` and the Dbo use it. Each rdbms
  IT inserts a value at the maximum length per sized column, which guards the DDL. No width-sync
  recipe. (The `Dbo.from` sweep it was to ride along with is already done, so this is its own pass,
  domain by domain.)
