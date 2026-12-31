# Vertebrates Domain

Conventions for the vertebrates domain: birds and reptiles today. Insects is the reference for everything not said here.
Design: [`2026-12-29-vertebrates-domain-design.md`](../../docs/plans/2026-12-29-vertebrates-domain-design.md).

## The three rules of the model

1. **A shared record holds only what every vertebrate has.** `VertebrateOrder`, `VertebrateFamily`, `VertebrateGenus` and
   `VertebrateSpecies` never grow a field that only one group can fill.
2. **A fact is a record of its own, attached to any rank.** Diet and activity are for every group. `BirdNesting` lives in
   `bird`; `ReptileVenom` and `ReptileBirth` in `reptile`. A new group adds a sub-package with its own facts and touches
   no existing record.
3. **The group is decided once, on the order** (`VertebrateOrder.group`). Nothing below it repeats the group. A page shows
   a fact because it is recorded, never because of the group. Only three places ask the group: `VertebrateFactsFactory`
   (which facts to read), the list pages, and a rank page's breadcrumb and safety notice.

## Facts found on a rank above

`VertebrateQuery.factsOf(order, ranks)` takes the ranks its caller has read, nearest first, and reads each kind of fact
for all of them in one batch. Each collection then says which fact holds for the rank (`VertebrateFactCollection.factFor`):
the nearest one, its own first. `VertebrateFacts.inherited(fact)` says whether it came from above, and the page then names
the rank.

**Venom is stricter.** Only `DANGEROUS` reaches the ranks below (`ReptileVenom.holdsBelow`). `MILD` and `NOT_VENOMOUS`
count only for the rank they were recorded for, since either could play down a dangerous relative. A rank's own record
always wins. When sources disagree, record the more cautious one.

## What a reptile's page must say

- A dangerous reptile's page opens with the notice, before any other fact, told by words and outline as well as colour.
- With no venom record: "We don't know yet if this is venomous. Don't touch it." Never "not venomous" by default. A page
  whose order could not be read says the same.
- Every reptile page says to watch and not touch.

`VertebratesPagesWebMvcTest` holds all three. Do not soften them.

## Placement on the tree of life

`placedIn` is a plain clade name with no foreign key. Orders carry it (`aves` or `reptilia`). A family carries one only
where the order leaves something unsaid: Squamata holds both lizards and snakes, so a snake family names `serpentes` and a
lizard family `reptilia`. A squamate family with none is listed "Snakes and lizards, not sorted yet", never as a lizard.
Clade links for Vertebrata and below go to `/vertebrates/clades/{slug}` from every console.

## Seed data

Real animals of one region, each fact cited to a published source through library's citations. The seed is deployed: the
same rows are in `deploy/migrations/2026-12-29-add-vertebrates.sql`. Facts are recorded only by seed data or a migration;
there is no form and no write command yet. The seed gives every rank its EOL page, the bird orders too, and a rank page
links to it at `/eol/pages/{id}`. EOL's imported tree still does not hold most bird orders, so theirs shows only the
trait facts EOL keeps under that page.

## Identification

`VertebrateIdentificationReceiver` keeps what EOL places under **Reptilia**: EOL has the birds there too, so one anchor
covers the two groups that are open and nothing else. A dog, a frog, a fish or a person finds no receiver.

- **No fact comes from a photo.** The receiver asks the model for no extra field and writes names only. A snake met this way
  has no venom record, and its page says nobody knows yet.
- **A written description never speaks of danger.** `VertebrateRankDescriber.SAY_NOTHING_OF_DANGER` goes with every source
  text, so prose cannot call a snake harmless beside a notice that says we do not know.
- A new order's group: Aves on its lineage is a bird, else Reptilia is a reptile. With no lineage, the model's class says so,
  and `Sauropsida`, which is both, is refused as unplaceable.
- A new squamate family is `serpentes` when Serpentes is above it on its lineage, else `reptilia`; with no lineage it stays
  null, which the reptiles list shows as "not sorted yet".
- The describer and the EOL page backfill place every rank under the class name `Reptilia`. EOL gives it no rank, so it
  agrees with a bird's lineage as well.

`VertebrateRankPhotoKeeper` moves a catalogue photo on and off a vertebrate page.

## Photos and sightings

A photo reaches a rank page only when a naturalist shares one from the journal and an admin approves it:
`VertebrateCommand.photos()` keeps it as an observation with an image under it, and takes it off again. Both seed files,
`vertebrate-images.json` and `field-observations.json`, are empty and stay so until a real one is contributed: an invented
sighting would be public. Tests insert `VertebrateTestOnlyPhotos` themselves.
