# The commands own the identification process: design

Status: Approved by Pat, 2026-12-19. Checked against `main` at `57f174dad`. Slice 1 shipped (`854867367`).
Amended 2026-12-20, approved by Pat the same day: [resumable identification](#amendment-2026-12-20-resumable-identification).
Where the two differ, the amendment holds.

## Intent

Pat, 2026-12-19: "Remember, the repositories must be simple" and "The commands should be responsible for the
process". Today controllers, workers and receivers run parts of an identification themselves, so the order of its
steps is spread over several classes, and one order is wrong: citations are written before the rank they cite is
saved. After this work every step belongs to a command, and controllers, workers and receivers only hand over.

## What is wrong today

1. **A failed save leaves stray citations.** In all three organism domains `prepare(PlacedAnswer, …)` calls
   `writeCitations` before `commit` runs the catalogue transaction (`InsectIdentificationReceiver:245`,
   `PlantIdentificationReceiver:333`, `ArachnidIdentificationReceiver:335`). The 2026-12-15 identification design
   put them in `commit`; the code drifted.
2. **Identification citations are written in three places per domain path**: the receiver's `writeCitations`, the
   describer's `cite` called from `commit`, and `IdentificationCommandImpl.cite` for a correction.
3. **The receivers are processes.** Each resolves names, searches features or calls the describer, saves, cites and
   publishes, in a class of 930 to 1,030 lines that no command owns.
4. **`EcologyIdentificationWorker` is a process.** It claims the request, reads the photo, asks for the
   identification and settles, fails or defers the request. The description workers, by contrast, call a command.
5. **The three Redescribe controllers run a process**: they check that the rank is catalogued and holds the
   placeholder, then publish the event themselves.
6. **"No release" is decided twice.** `IdentificationCommandImpl.place` checks for a release and counts it; EOL's
   `place(lineage)` throws for the same state. The three describers call `place(lineage)` and catch the exception.
7. **The photo's grid cell is worked out twice before the request is saved**: in `IdentificationController.identify`
   and in `EcologySightingCommandImpl.recordIdentified`. `IdentificationCommandImpl.identify` then resolves it a
   third time, from a stored photo that no longer has any metadata.

## Goals

- A failed catalogue save leaves no citation behind.
- Each process has one command that shows its steps in order.
- Identification citations are written by one loop, in `IdentificationCommandImpl`.
- "No release" is decided once, by EOL; the photo's cell is worked out once, by `recordIdentified`.

## Non-goals

- No change to what is catalogued, described or cited, to citation names and notes, to routing, prompts, budget
  rules or any page. Insects keeps citing every rank from the identified one up, and naming citations
  `eol-<rank slug>`; plants and arachnids keep citing new ranks only, as `eol-<rank slug>-<page id>`.
- No schema change and no repository change, except the identification domain's two records (amendment).
- No shared base class for the three domains' commands. They are alike, but merging them is a separate question.
- The EOL identification design's step 3 (insects placed from EOL's lineage) is not part of this.

## Anti-goals

- A new layer that only forwards calls. A class that stops owning steps must get smaller, or go.
- A weaker test. Each test keeps its subject; where a seam it used is gone, it checks the stored result instead.
- A slice that mixes moving code with changing behaviour.

## Approaches

**Who owns the steps now in the receivers** (Pat chose 1, 2026-12-19)

1. **Split.** `IdentificationCommand` owns what every domain shares, citing included; a command in each organism
   domain owns its catalogue write and queues ranks for description. Cost: the receiver hands its citations back.
2. Each domain owns all, citing included. The port changes less, but the citing order is kept right three times.

**How `IdentificationCommand` calls a domain** (Pat chose 1, 2026-12-19; 2 since the amendment of 2026-12-20)

1. **One `catalogue` call.** Only `IdentificationCommandImpl` calls `prepare` and `commit`, always one after the
   other. Merging them removes the port's type parameter and puts the order in one place. Cost: the receiver tests
   are reworked.
2. Keep `prepare` and `commit`. Less test churn; the order stays split between two commands.

## Design

```
/identify, sighting form → SightingCommand              check, store the photo, queue the request
EcologyIdentificationWorker (thread and permit only)
  → EcologyPendingIdentificationCommandImpl.identify    claim, identify, settle, fail or defer
    → IdentificationCommand.identify                    gates, store, charge, ask, place, route
      → IdentificationReceiver.catalogue
        → the domain's identification command           resolve names, describe, save, queue ranks
      ← the landed rank and its citations
      cite each one
Redescribe button → DescriptionCommand.redescribe       check for the placeholder, queue the rank
```

### The receiver port (identification-api)

Since the amendment the port keeps `prepare`, `commit` and its type parameter: the single `catalogue` below is not
built. Read `catalogue` in the sections that follow as `prepare` then `commit`.

```java
/** The rank an identification landed on, and the citations to attribute now that its ranks are saved. */
public record Catalogued(EntityRef landed, List<RankCitation> citations) implements ValueObject { }

/** One citation of one catalogued rank, with the note its attribution carries. */
public record RankCitation(EntityRef rank, OnlineSource source, String note) implements ValueObject { }

public interface IdentificationReceiver {                    // no type parameter
    // domain, anchor, anchorAliases, alwaysExplainRouting, expertWord, extras, followUp, catalogued and
    // pageCitation are unchanged
    Catalogued catalogue(PlacedAnswer answer, @Nullable String followUpReplyJson);
    Catalogued catalogue(PagePlacement page, Runnable beforeModelCall);
}
```

- `catalogue` finishes every external call before it opens its one transaction, as `prepare` and `commit` do today.
  `beforeModelCall` keeps its contract: run once, just before the first model call, and not at all without one.
- `RankCitation` is not library's `CitationAttribution`, because `identification-api` may not depend on
  `library-api`. `IdentificationCommandImpl` turns one into the other.

### The organism domains' commands (insects-, plants- and arachnids-core)

Each core gets a package-private class: `InsectIdentificationCommand`, `PlantIdentificationCommand`,
`ArachnidIdentificationCommand`. It is not on the domain's public `*Command` interface, because an organism api may
not depend on `identification-api`, whose types it takes. For both `catalogue` methods the order is:

1. resolve the names and the ranks already held;
2. describe, where the path describes inline; resolve features (insects);
3. build the citations, and check each one's rules here: one that fails to build or breaks its rules is noticed and
   left out. Today `attributeCitation` refuses it and the rank still lands; left in, it would fail the prepared
   aggregate's own check and refuse the whole save;
4. save, in the domain's existing transaction;
5. publish the ranks to describe;
6. return `Catalogued`.

The receiver keeps its identity (domain, anchor, aliases, expert word, extras) and passes `followUp`, `catalogued`,
`pageCitation` and `catalogue` to the command. It is a small adapter from the port to the command.

`CatalogIdentification` and `IdentifiedRankEntity` move from insects-api to insects-core, where plants and arachnids
already keep theirs; only insects-core and its test context use them. Each domain's prepared aggregate carries its
`RankCitation`s in place of `factCitations`.

### Citing (identification-core)

After `catalogue` returns, `IdentificationCommandImpl` attributes the citations in one loop, each in its own library
transaction: one that fails is noticed and the rest go on, as today. That loop serves a photo's citations, a
correction's fact citations, its EOL page and its other links, in that order. The N+1 suppression that justifies a
transaction per citation is then needed once for identifications, not once per domain.

`*DescriptionCommandImpl` still cites the facts of the descriptions it writes in the background, through
`*RankDescriber.cite`. That is another process, already ordered save then cite.

**Order against the background:** the ranks to describe are now published before the identification's citations are
written, as a correction's page and links already are. This is safe: the description command cites a rank only
after a model call and its own save, and a library attribution reuses a citation that already exists.

### A pending request (ecology-core)

`EcologyPendingIdentificationCommandImpl` gets a package-private `identify(PendingIdentificationId, BooleanSupplier
stopping)` holding what `EcologyIdentificationWorker.work` does today and the helpers below it. It is not on
`JournalCommand`, because only the worker may call it; the worker already holds `EcologySightingCommandImpl` for
`recordKept` the same way. `stopping` tells the command the app is shutting down, so an interrupted request gives its
claim back instead of failing.

The worker keeps the event subscription, the threads, the permits and `close()`. All of these stay as they are:
what is charged, which refusals defer, when the interrupt flag is cleared, and the conditional writes.

### Redescribe (the three organism domains)

`DescriptionCommand.redescribe(<Domain>RankName rank)` reads the rank, checks the placeholder and publishes
`<Domain>RanksToDescribe`. It answers a `Redescription`, an enum nested in `DescriptionCommand`: `QUEUED`,
`NOT_CATALOGUED` or `NOT_A_PLACEHOLDER`. The last two are counted at INFO under today's names (`rankCatalogued`,
`isPlaceholder`), now by the command. The controller checks the name it was sent, calls the command and shows the
notice for the answer; it no longer holds `DomainEvents` or the query.

### No release (eol-api, eol-core)

`TaxonQuery.place(EolProposedLineage)` answers `Optional<EolPlacement>`: empty when no release is imported, counted
there at WARN as `currentRelease`. The overload that takes a release goes. Then:

- `IdentificationCommandImpl` routes by the model's names when it is empty, as today. Its own `releaseImported`
  check and count go. A placement that throws is still noticed there and treated as none.
- The describers keep the placeholder when it is empty. They still catch a placement that fails.
- `placeAll` is unchanged: its one caller, the EOL page backfill, cannot do anything without a release.
- `IdentificationCommandImpl.pagePlacement` still reads the release, because a placement carries its name. Without
  one it refuses a correction as `UNKNOWN_PAGE`, as today.

### The photo's cell (ecology, identification)

The model keeps getting the sighting's area, which is the photo's own cell unless the naturalist cleared it. Nobody
can type a cell: the page fills two hidden fields from the photo and offers a Clear button. Pat's photo location
design (2026-11-08) gives that cell to the model as range context. So:

- `IdentificationController` passes the posted cell as it is; `recordIdentified` resolves it against the photo.
- `IdentifyRow.area` goes. Nothing reads it, and its Javadoc describes a typed cell that does not exist.
- `IdentificationCommandImpl.identify` uses the area it is given and no longer reads the photo for one. Its only
  caller is the pending request, whose photo was stripped when it was submitted. It still strips the metadata.

## Slices

Each is one reviewable commit on its own, green at its gate, and in this order: 1, R1, 2, 3, 4, R2, 5 to 9, R3.
R1 to R3 are described in the amendment.

| # | Slice | Modules | Behaviour change |
|---|---|---|---|
| 1 | **Cite after the save.** `commit` returns `Catalogued`; `prepare` builds citations and writes none; `IdentificationCommandImpl` attributes them all. `CatalogIdentification` moves to insects-core | identification-api, -core; insects-api; insects-test-context; the three organism cores | A failed save leaves no citation |
| 2 | **EOL decides "no release".** `place` answers an `Optional`; the overload goes | eol-api, eol-core, identification-core, the three cores; a test in language-model-test-context | "No release" is counted by EOL, not by identification |
| 3 | **One cell.** The controller stops resolving; `IdentifyRow.area` goes; `identify` stops resolving | ecology-api, ecology-core tests, identification-core, identification-console | None |
| 4 | **The pending request's process moves** into `EcologyPendingIdentificationCommandImpl` | ecology-core | None; counts move to the command's name |
| 5 | **`redescribe` in insects** | insects-api, -core, -console, -test-context | None; counts move to the command's name |
| 6 | **`redescribe` in plants and arachnids**, the same change | their api, core, console | As slice 5 |
| 7 | **`InsectIdentificationCommand`**: the receiver's process moves, `prepare` and `commit` included; the receiver delegates | insects-core | None; counts move to the command's name |
| 8 | **`PlantIdentificationCommand`**, the same move | plants-core | None; counts move to the command's name |
| 9 | **`ArachnidIdentificationCommand`**, the same move | arachnids-core | None; counts move to the command's name |
| 10 | Dropped by the amendment: one `catalogue` call | | |

Slice 1 fixes the defect and comes first. Slices 2 to 6 do not depend on each other. Slices 7 to 9 only move code.

## Tests

- **Slice 1, the order:** in identification-core, over `IdentificationReceiverMock` and the real library, a receiver
  that fails to commit leaves no citation, and one that commits has every citation it returned attributed.
- **Slice 1, each domain:** with the real library, the receiver writes no citation itself, whether its save works or
  fails, and returns the ones it wrote before. A citation that breaks its rules is left out and the rank still lands.
  Receiver tests that read citations from the library after `commit` read the returned ones instead.
- **Slice 2:** `place` with no release answers empty and is counted once; an identification is still routed by the
  model's names, and a description keeps the placeholder.
- **Slice 3:** the model is told the photo's cell when the form posts none, and no cell when the photo has no
  location either.
- **Slices 4 to 6:** tests follow their subject from the worker or controller to the command. The worker keeps tests
  of its threads, permits and shutdown; a controller keeps one per notice.
- **Slices 5 and 6:** the domain's command now needs a `DomainEvents`. Console tests give it the recording events their
  configuration already has; `InsectsTestContext`, which supplies its own today, must accept them. The plants and
  arachnids graphs reach more than one provider of `DomainEvents`, so those tests must choose one.
- **R1:** a run stopped after the save has its citations written by `resume()`; one stopped before it has its record
  deleted and cites nothing; a citation that fails stays owed and is written later; a fresh record is left alone.
- **R2:** a request resumed with a stored reply makes no photo call and no charge; a reply that is not kept is never
  stored; a retried request never reads an old reply.

Every slice runs `mvn verify` for its modules and their dependents, `mvn rewrite:run` and the credential and version
greps. Observer checks are written as usual; the observability review stays on hold until Pat says otherwise.
Each slice updates the `CLAUDE.md` files and Javadoc that describe what it moves.

## Left to the builder

- Private helper classes inside a core, if a domain's command is still too long to read after its move.
- Method names inside the new commands, and the exact wording of Javadoc.
- Whether slices 5 and 6 share a pull request.

## Calls made in the design, approved with it

1. The photo's own cell keeps going to the model (the 2026-11-08 design), so `IdentifyRow.area` is deleted.
2. `identify` for a pending request stays off the public `JournalCommand`.
3. The organism domains' identification commands are package-private.
4. `CatalogIdentification` and `IdentifiedRankEntity` move to insects-core.
5. The order of the slices.

## Amendment, 2026-12-20: resumable identification

Approved by Pat, 2026-12-20. Nothing here is built yet. Checked against `main` at `d57ff8487`.

Pat, 2026-12-20: "Transactions should not cross domain boundaries even though it's technically possible. The preferred
strategy is to assume a process might be interrupted and structure it in such a manner that it can be resumed or
resolved from its last successful step."

### What is lost today

1. **Citations, when the app stops between the save and the citing loop.** Nothing records that they were owed. Plants
   and arachnids cite new ranks only, so identifying the organism again finds no new rank and cites nothing.
2. **A citation that fails to write.** `attribute` counts it and goes on; nothing tries again.
3. **The model's reply, when the app stops hard after it arrives.** `resume()` picks the request up once its claim is
   10 minutes old and starts over: a second model call and a second charge.
4. **The facts a background description cites.** `*DescriptionCommandImpl` saves the text, then cites. Once the text
   is saved the rank no longer holds the placeholder, so it is never described, or cited, again.

### Design of the amendment

Two things are stored, both in the identification domain, as two records because they live for different lengths of
time.

**Citations owed**: the landed rank, its `RankCitation`s and when they were stored.

1. The ranks and citations are worked out, as now.
2. The citations owed are stored. If that fails, nothing is saved and the identification fails.
3. The organism domain saves the ranks, in its own transaction.
4. Each citation is written in its own library transaction, and crossed off. One that fails stays owed.
5. With none left, the record is deleted.

A scheduled `resume()` takes records older than 10 minutes, so it never meets a run still working. If the landed rank
is in the catalogue, it writes what is still owed. If not, the save never happened, and it deletes the record. The
receiver answers whether it holds the rank, through a new lookup by `EntityRef`. Corrections need nothing more: their
links are stored as owed with the rest, also when the rank was already catalogued. The record outlives a discarded
request on purpose: the ranks stay, so their citations must too. It holds nothing about the naturalist.

**The model's reply**: the raw JSON of the first reply and, for insects, of the follow-up, under the request's
`PendingIdentificationId` (a typed id in `identifiers`, so identification may hold it).

- `identify` takes the request's id. When a reply is stored for it, it skips the rate gate, the charge and the photo
  call, reads the stored JSON again and goes on from EOL's placement.
- Only a kept answer is stored, and only after the follow-up turn. So no reply about a photo that revealed an address
  is ever written, and the live `VisionExchange` never has to be resumed. A stop between the two turns starts over.
- Ecology says when a request is over, through a new `IdentificationCommand.forget(PendingIdentificationId)`: after
  the sighting is recorded or the request settled, when the worker finds the request gone, and before a discard or a
  retry. A retry must forget first, because it may name another target or bring another photo.
- A stop between ecology's write and `forget` leaves a reply nobody will read. The scheduled job deletes replies
  older than 30 days, as long as a settled request is kept.

### Where this differs from the hand-over note

- **The prepared ranks are not stored.** The note is right that a prepared write cannot simply be repeated: plants and
  arachnids insert without looking. But `prepare` reads the catalogue first, so running it again from the stored reply
  prepares only what is missing. It can repeat a text call, uncharged, for a new plant species whose reply lacked its
  growth habit or life cycle, or a new arachnid family whose reply lacked its strategy.
- **Two records, not one.** One record would have to outlive a discarded request for its citations and vanish with it
  for its reply.

### Slice 10

Slice 10 was to merge `prepare` and `commit` because nothing happens between them. Storing the citations owed now
does. So the two calls stay, with the type parameter, and slice 10 is dropped. `prepare` answers something that shows
its citations and the rank it will land on; that change is part of R1.

### Where the records are kept: decided

Pat, 2026-12-20: "Keep them in the identification domain. That opens the opportunity for identification to persist raw
JSON responses if necessary. Also it is the module responsible for and governing the process so we should not mix it's
responsibilities into the organism domains".

1. **In the identification domain** (chosen). The citing loop stays in one place. Cost: `resume()` has to ask whether
   the save happened, and slice 10 goes.
2. In each organism domain, in the same transaction as the ranks. There is never a doubt whether the save happened,
   but it takes three tables and three jobs, and puts part of the process back into each domain.

The same reasoning puts the reply in identification too. An earlier draft had it on ecology's pending request row,
which would have deleted it with the request; `forget` does that instead.

### Slices of the amendment

| # | Slice | Place in the order | Why there |
|---|---|---|---|
| R1 | **Citations owed**: the repository, storing before the save, crossing off, `resume()` and its job | Next, before slice 2 | It closes the loss that slice 1 left open |
| R2 | **The stored reply**: its repository, resuming from it, `forget` and the clean-up | After slice 4 | Slice 4 moves the code it changes |
| R3 | **Background descriptions owe their citations too** | After slice 9 | It may need a different test of "saved": the rank no longer holds the placeholder |

Slices 2 to 9 are otherwise unchanged. Slice 10 is dropped.

### Calls made in the amendment, approved with it

- The reply is kept in identification, following Pat's reasoning for the citations.
- Slice 10 is dropped, which reverses the earlier choice of one `catalogue` call.
- R3 is part of this effort: background descriptions lose citations the same way.
- A citation that keeps failing stays owed, is tried again at each run and is counted at WARN. It is never dropped.
- A request that fails after the reply is asked again from the start when the naturalist retries it, as today.

### Not covered

- The ranks to describe are published in memory. If the app stops before they are described they keep the placeholder
  until a later identification or the Redescribe button queues them, as today.
- A hard stop leaves the staged copy of the photo in the image store, as today.
- Whether any citation has been lost since slice 1 shipped was not checked.
