# Ecology Domain

A naturalist's private log of what they saw. Design:
[`docs/plans/2026-12-13-ecology-domain-design.md`](../../docs/plans/2026-12-13-ecology-domain-design.md).
Sub-context `log` (package `com.naturalist.ecology.log`) is the only one so far.

## Vocabulary

**Sighting** — `Entity`. What a naturalist saw at one time: one or more participants and the interactions
among them (none for one organism), with optional zone, sub-zone, grid cell, notes and vision identification.
**Watch** — `Entity`. A timed watch (1 minute to 4 hours) of one target and what came to it. An empty `found`
means "watched, saw nothing", and that is data.
**Story** — `Entity`. The naturalist's own plain-text account (title, body), linked to their sightings and watches.
**Participant** — `ValueObject`. A catalogue entry at any rank as an `EntityRef`, with optional count and stage.
**Interaction** — `ValueObject`. `(subject, InteractionKind, object)` between two participants of one sighting.
**InteractionKind** — closed enum; `label()` for display, `ontologyTerm()` the matching TraitBank predicate
where one clearly means the same (none yet).
**Condition** — never stored on an entry; looked up when read (sensor readings, precipitation, soil profile),
so data recorded later still counts. **Pattern** — computed on demand over one naturalist's own log; sightings
say "where you saw it", never "prefers"; only watch rates may be called a preference.

## Rules

- **Owner-only.** Every entry belongs to `observedBy` / `writtenBy`; every query and command is scoped to the
  signed-in naturalist, and nothing here is visible to anyone else.
- **Copy rules.** An entry copies nothing from the catalogue or from conditions: participants are `EntityRef`s,
  and zone, soil and weather are read at display time, never snapshotted onto the entry.
- `Entity` ids are UUIDv7 (`SightingId`, `WatchId`, `StoryId`, `SightingPhotoId`, in `domains/identifiers`) and
  never cross a domain boundary by value.
- Invariants are named for the rule they state (`participantsDistinct`, `targetNotFound`, ...), so a refusal
  is countable by name.
- **Patterns of one participant.** For `Of(X)` a watch is in the pattern when X is its target or among its finds;
  X counts as seen on a watch that targeted it (even an empty one) and on a watch that found it. Only watches
  that targeted X give rates ("visitors per 10 minutes"). `Between` counts only watches of the object.
- **The log is one list.** `/log` pages newest first across sightings, watches and stories with a keyset cursor
  (`LogCursor`: instant, then id); each kind answers `olderThan(owner, cursor, limit)`. The merge lives in core:
  `LogQuery.timeline().page(owner, cursor, size)` (`EcologyTimelineQueryImpl`) answers a `LogTimeline` of
  `LogEntry`s (`OfSighting` / `OfWatch` / `OfStory`) in `LogEntry.NEWEST_FIRST` order and the `older` cursor, from
  one read per kind. The console only words and renders it.
- **Behaviour lives in core, the console only renders.** A pattern carries the entries behind its counts
  (`Pattern.entries()`, newest first, from the pattern's own reads). The participant picker's search, the codec's
  `supports` filter and the cap are `ParticipantQuery.search(term, limit)` (`EcologyParticipantQueryImpl`), which
  answers `ParticipantCandidate`s (reference and stored rank).
