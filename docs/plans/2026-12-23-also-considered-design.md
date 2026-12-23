# Also considered: settle a doubtful identification before sharing — design

Status: **Unreviewed draft**, 2026-12-23. Pat has not reviewed or approved it; build nothing from it until then. On
hold until the observability task is done. Checked against `main` at `06732518b`.

## Intent

Pat, 2026-12-23: "We need a process for identifying the most accurate placement and moving one to the other".

The case: two photos of the same kind of butterfly, a Gulf Fritillary, stood under two genera. The July photo was
identified as *Agraulis vanillae* (0.96). The December photo was identified as *Euptoieta claudia* (0.82), with
*Speyeria coronis* (0.10) and *Agraulis vanillae* (0.07) as runners-up. It was shared and approved, so the wrong name
was public until Pat corrected it. Both genera are placed correctly; the photo was misidentified.

Moving works today. What is missing is the prompt: nobody was told that the right species had been considered and was
already in the catalogue, with a photo to compare.

A runner-up the catalogue already holds is a good signal. Of the 12 sightings in the local database with an
identification, 3 have a species runner-up the insect catalogue holds, and 2 of those 3 now stand under it: this one
and *Battus philenor*. The sample is small.

## Today

- `Sighting.identification` keeps the model's confidence, evidence and runners-up (`sighting_candidate`). The sighting
  page shows none of it. The photo review page shows confidence and evidence, not the runners-up.
- `SightingCommand.correctIdentification` moves the participant, its interactions, photo tags and shared photos. It
  leaves `identification` untouched, so a corrected sighting still holds evidence for the old name, and nothing
  records which organism that evidence was for.
- A sighting has one identification but may have several participants. Which one the model named is not stored.
- `PhotoCommand.submit` accepts any photo that shows the subject, from the sighting page and from the rank pages.

## Goals

1. An identified sighting shows its owner what the model answered, why, and what else it considered.
2. When a runner-up is catalogued, the owner can compare it with their photo and choose: keep the name, or move to it.
3. A photo cannot be submitted for sharing under a doubtful name until its owner has chosen.
4. After a correction, the model's old reasoning is never shown as support for the new name (for identifications made
   from slice 2 on).

## Non-goals

- No new model call, and nothing is charged.
- Mistakes where the right species was not a runner-up. "Correct the identification" still covers them.
- A flag on public pages, or notifying owners.
- Re-checking photos already submitted or shared.
- **Removing the pages a correction leaves empty** (here *Euptoieta* and *Euptoieta claudia*). See Follow-ups.

## Anti-goals

- Changing a name for the owner. Pat, 2026-12-23: the photo's owner decides. A reviewer can approve or return only.
- A second way to move a sighting. Every move goes through `correctIdentification`.
- Asking the same question twice. "Keep" is remembered.
- Presenting confidence as proof. The wrong answer here scored 0.82.

## Approaches

- **A. Compare before sharing (Pat's pick, 2026-12-23).** Uses the saved runners-up; free. Misses a mistake whose right
  answer was not a runner-up.
- **B. Add a model check** against the catalogued photos of the family. Catches more, spends budget on each check, and
  its advice can be wrong too. It can later feed the same screen.
- **C. A flag on the public page.** Catches older mistakes, but only once the wrong name is public, and needs
  notifications.

## Design

### What the owner sees

Below "Who took part", only when the sighting has an identification:

```
What the identifier said
Variegated Fritillary (Euptoieta claudia) · 82%
"Orange wings held half-open showing tawny-orange base color …"

Also considered
  Coronis Fritillary (Speyeria coronis) · 10%
  Gulf Fritillary (Agraulis vanillae) · 7%      in the catalogue

Is it one of these?
  [your photo]          Variegated Fritillary     [Keep this name]
  [catalogue photos]    Gulf Fritillary           [It's this one]
                        Field marks: …
```

- Runners-up are listed highest confidence first, unscored ones last with no percentage. No runners-up, no list.
- A catalogued runner-up links to its page. One that is not is plain text: "Or give its EOL page" already covers moving
  to it.
- "Is it one of these?" appears while the answer is **open** (below).
- After "Keep this name": "You compared these and kept Variegated Fritillary." The list stays.
- After a correction: "The identifier said Variegated Fritillary. You changed it." The evidence stays, under that line.
- An identification with no stored answer (every row before this change) reads "The identifier said:" with no name.

### The stored answer

`Sighting.identification` becomes a new ecology value object, `SightingIdentification`:

| Component | Meaning |
|---|---|
| `Identification model` | confidence, evidence and runners-up, unchanged |
| `@Nullable EntityRef answer` | the organism the identification landed on; null on older rows |
| `@Nullable Instant keptOn` | when the owner chose "Keep this name"; null until then |

The kernel's `Identification` does not change, because insects, plants and arachnids store it too. `answer` is written
once, from the `EntityRef` the identification lands on, and never changes. A correction changes the participant only, so
**corrected** means "`answer` is no longer a participant". That needs no flag. `keptOn` requires an `answer`.

Storage: four nullable columns on `sighting` (the answer's domain, rank and name through `ParticipantRefCodec`, all set
or all null, and `identification_kept_on`), in `ecology.sql` and a migration in `deploy/migrations/`. The test
repository keeps the same rules. Old rows are not backfilled: the participant of a corrected sighting is not what the
model said, and nothing tells the two apart.

### When the answer is open

A sighting's answer is open when all of these hold:

1. it has an identification with an `answer`, and `keptOn` is null;
2. `answer` is still a participant;
3. at least one runner-up is a **rival**: the catalogue holds it, it is not `answer`, it is not an ancestor of
   `answer`, and it is not another participant of the sighting. When one rival is an ancestor of another, only the
   narrower one is asked about.

A catalogued species below a genus answer is a rival: choosing it narrows the name, which is a correction.

Runners-up are the model's words, so they are matched when read, never stored as references. "Agraulis vanillae"
matches the slug `agraulis-vanillae`; "Vespula sp." matches the genus `vespula`; anything that does not turn into a
valid slug is not catalogued. A match counts only when `ParticipantRefCodec` supports its domain. The lookup is one
batched catalogue read for all names (`Catalog` gains a set form of `findBySlug`).

This rule lives in ecology-core, in one place, used by the page and by `submit`. The console only renders it.

### The three choices

- **Keep this name.** New `SightingCommand.keepIdentification(viewer, id)`: owner only (another naturalist's sighting is
  not found), refused when there is no `answer` or it is no longer a participant. Sets `keptOn`. Keeping twice changes
  nothing.
- **It's this one.** Posts the existing `/journal/sightings/{id}/correct` with `from` = `answer` and `to` = the rival.
- **Neither.** "Correct the identification" stays where it is. Correcting to anything closes the question.

### Comparing

For each rival, at most 3 public catalogue photos of it or of the ranks below it (tiles, newest first), so a genus
shows its species' photos, and its own field marks. A rival with neither still gets its name, link and
button. The owner's side shows their photos tagged with `answer`.

Ecology may not read the organism domains, so this comes through the port that already bridges them:
`SharedPhotoReceiver` gains a batched read beside `ancestors`, answering photos and field marks for a set of its
domain's references. The three app adapters implement it over each domain's batched read of a rank's photos and those
below it (`forRankHierarchies`: insects and arachnids have it, plants gains it in slice 3). A domain with no batched
field-mark read answers photos only. A domain that fails is counted and its rivals show without photos:
the page never fails for it.

### Sharing waits

`PhotoCommand.submit` refuses, counted as `identificationSettled`, when the subject is the sighting's `answer` and the
answer is open. Photos shared for another participant are not affected. The refusal is a typed exception, so the
console can say why. If a domain's ancestors cannot be read, an ancestor may count as a rival and hold sharing back:
that failure is counted, and a retry or "Keep this name" clears it.

- On the sighting page, the Share button for that organism is replaced by "Compare first", linking to the question.
- A rank page's Share button still posts. When refused for this reason, the naturalist lands on the sighting page with
  "Is it one of these? Choose before you share this photo." Other refusals behave as today.

### The reviewer

The photo review page adds the runners-up, and one line when it applies: "The owner compared these and kept the name"
or "The identifier said X; the owner changed it". When the
identification has no stored `answer`, the page adds the runners-up only, whenever the photo was submitted. For an
older sighting that was corrected, the reviewer still sees the old evidence beside the new name: nothing stored tells
them apart.

### Observability

Each new refusal is counted where it is thrown. "The answer is open" is a decision, observed at INFO by the command that
refuses. A runner-up that matches nothing is ordinary and is not a violation.

## Slices

Each is one reviewable change, green at its gate.

| # | Slice | What Pat can see |
|---|---|---|
| 1 | **Also considered.** The section on the sighting page: confidence, evidence, runners-up, links to catalogued ones. The batched catalogue lookup. No storage change, so it reads "The identifier said:" with no name | The list, on every identified sighting, old ones included |
| 2 | **The stored answer.** `SightingIdentification`, the columns, the migration; the corrected line | New sightings name the answer; a correction is marked |
| 3 | **Compare and choose.** The open rule, the port's read, plants' batched photo read, `keepIdentification`, "It's this one" | The question, with photos |
| 4 | **Sharing waits**, and the reviewer's lines | A doubtful photo cannot be submitted |

## Tests

- The open rule: each condition alone closes it; a rival below a genus answer opens it; an ancestor does not.
- Matching: a binomial, "sp.", mixed case, a name that is not a valid slug, a catalogued name from an unsupported domain.
- A correction leaves `answer` as it was, and closes the question; so does an edit that removes the participant.
- `submit` refuses an open answer, accepts it after Keep, and accepts another participant's photo meanwhile.
- The Pat case, end to end in ecology's test context: answer *Euptoieta claudia*, runner-up *Agraulis vanillae*
  catalogued; submit refused; "It's this one"; submit accepted under *Agraulis vanillae*.
- Repository contract: both adapters store and read back all three parts, and refuse `keptOn` without an `answer`.
- Page reads: a fixed number of reads whatever the number of runners-up (the N+1 gate).

## Claude's calls, for Pat to check

1. An older identification shows the list but never asks the question or holds back sharing.
2. The question appears for any catalogued runner-up, however low its score. This one scored 0.07.
3. A rival without photos still holds back sharing until the owner chooses.
4. "Keep" is final for that identification, even if another runner-up is catalogued later.
5. Only the owner sees the section on the sighting page; the reviewer sees the lines above, as today for evidence.

## Left to the builder

Names of types, columns and routes not given here; exact wording; where the section sits on a narrow screen.

## Follow-ups (not this project)

- **Empty pages after a correction.** No organism domain has a process to remove a rank today, and a rank can carry
  features, citations and a parent it created. It needs its own design. Slice 2 makes the candidates findable: an
  `answer` that is no longer a participant. *Euptoieta* predates that and needs naming by hand. Having no photos is
  not enough to go by, because 8 seeded species have none.
- Approaches B and C, if mistakes still get through.
