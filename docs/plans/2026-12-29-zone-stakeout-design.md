# Zone stakeout

Status: approved by Pat, 2026-12-29. Built; the migration is not run anywhere yet.

## Why

A stakeout today starts by choosing one organism to watch. Pat wants a naturalist to be able to start with a place
instead: settle in, watch it for ten minutes, look under the leaves, in the soil and up in the trees, and describe
what they see, whether or not they can name it. It is the outdoor part of reading about a relationship, going out to
look, recording it and writing a story. The first audience is someone just starting to explore.

## Goals

- Record, view, correct and delete a stakeout of a zone. One that found nothing is still worth recording.
- A find can be described in the naturalist's own words and named later.
- Organism stakeouts, their patterns and every existing URL behave as before.

## Not in this work

- The naturalist app (`apps/naturalist-app`), a countdown timer, photos on a stakeout, and accounts for children.
- Identifying a find from a photo: a sighting does that.
- A zone stakeout never says what a creature "prefers", and never gives a rate.
- Nothing about a stakeout becomes visible to anyone but its owner, its zone included.

## Decided by Pat, 2026-12-29

- A find may be in the naturalist's own words.
- Zones only: a zone stakeout is always in a zone the naturalist may use, their own or one shared with everyone. A
  smaller spot ("under the oak") goes in the notes.
- A find records where they looked, not an interaction. What the creature was doing goes in their own words. One
  creature acting on another is a sighting.
- One stakeout type that watches either an organism or a zone (approach 1).

## Approaches

1. **One stakeout with two kinds of target.** Chosen. The timeline, stories, conditions, correcting and deleting are
   reused, and the compiler finds every reader of the target. It changes the existing types and tables.
2. **A separate zone stakeout type.** Leaves today's code alone, but repeats most of the stack, and the timeline,
   stories, conditions and patterns each need a second source.
3. **Make the target and the interaction optional.** Rejected: it allows stakeouts that mean nothing.

## The model

```
StakeoutInfo.target : StakeoutTarget (sealed)
    OfOrganism(Participant participant)
    OfZone()                                  the zone is StakeoutInfo.zone, held once

StakeoutFind(id, stakeoutId, Found found)
    Found (sealed)
        Visitor(EntityRef subject, InteractionKind kind, Integer count)                    as today
        Spotted(EntityRef? subject, String? words, LookedWhere? where, Integer? count)

LookedWhere: UNDER_A_LEAF, ON_A_PLANT, IN_THE_SOIL, ON_THE_GROUND, IN_A_TREE, IN_THE_AIR
```

Rules, each with its own name so that a refusal can be counted:

- `watchedZoneGiven`: a stakeout of a zone has a zone. The sub-zone stays optional.
- `findsMatchTarget`: an organism's stakeout holds only `Visitor`s and a zone's only `Spotted`s.
- `namedOrDescribed`: a `Spotted` has an organism, words, or both. Words are at most 200 characters.
- `findsDistinct`: visitors as today. Two spotted finds may not have the same organism, words and place.
- `targetKindUnchanged`: a correction cannot turn an organism's stakeout into a zone's, or the reverse.

Naming a find later is a correction that adds the organism. The original words stay, so "tiny green beetle" is still
there beside its name.

**Patterns.** An organism named in a zone stakeout counts as seen there: its dates and its list of entries include
that stakeout. Only stakeouts that targeted an organism give rates, as now. Finds in words only are in no pattern.

**Conditions** are looked up from the zone and the time, as for any stakeout.

## The screens

```
Watch a place
  When the stakeout began   [            ]     Minutes watched [10]
  Zone [ Front yard v ]     Sub-zone (optional) [ v ]     Add a zone

  What you saw (leave empty if nothing came)
  Look under a leaf, dig in the soil, look up into the trees.
    In your words      [ tiny green beetle, eating the edge ]
    Its name, if known [ search ]
    Where you looked   [ Under a leaf v ]    How many [   ]     Remove
  [Add something you saw]

  Notes (optional)
```

- New addresses: `GET` and `POST /journal/stakeouts/zone/new`, with `?zone=` to choose the zone. Viewing, editing and
  deleting stay at `/journal/stakeouts/{id}`, and the edit page shows the form for that stakeout's kind.
- `/journal` gets a "Watch a place" button beside "Record a stakeout". A zone page gets "Watch this zone" beside
  "Record a stakeout here", and "Add a zone" returns to this form.
- With no zone to choose, the page asks the naturalist to add one first.
- The journal row reads "Watched Front yard for 10 minutes". If the zone is no longer shared with them, it shows the
  name the journal already uses for a zone it cannot show, and the stakeout can still be corrected.
- An empty one says "Nothing came. That is worth knowing too."

## Storage

One migration in `deploy/migrations/`, with the same change in `schema/ecology.sql`. It changes no stored data.

- `stakeout`: the target columns become nullable. A CHECK holds each row to a whole target, or to no target and a
  zone.
- `stakeout_find`: the subject columns, `kind` and `count` become nullable, and `words` and `looked_where` are added.
  A CHECK holds each row to one of the two shapes.
- The database cannot check that a find's shape matches its stakeout's target. The aggregate does.

The previous version's `db-init` refuses the changed columns, and that version cannot read a zone stakeout, so take a
dump before the migration and restore it to go back (`docs/runbooks/local-stack.md`). The migration is run by hand, and only when Pat says so.

## Tests

- Model: each rule above, both ways.
- One repository contract, passed by the mock and Postgres: both kinds stored and read back, and an organism found
  in a zone stakeout.
- Core: record, correct (naming a find included), delete, an empty stakeout, a zone the naturalist may not use, and
  another naturalist's stakeout. Patterns: seen, but no rate.
- Console: the new form, the page, editing, the journal row, and today's organism form unchanged.

## Calls made here, for Pat to check

- "How many" may be left blank for a zone find, so "lots of ants" need not become a made-up number.
- "Where you looked" is optional.
- The original words stay after a find is named.
- A correction cannot change what kind of stakeout it is.
- The form is its own page rather than a switch on today's form.
