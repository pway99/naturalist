# Background rank descriptions — design

Approved by Pat, 2026-12-16.

## Why

Redescribing Vespidae on the rebuilt app showed that no description has ever been written in the running app: it
wires `NoOpTextGenerationService`, so every parent rank an identification creates, in insects, plants and arachnids,
keeps the placeholder. Wiring the real `AnthropicTextGenerationService` puts a 5–20 s model call on the visitor's
request, and `docs/resilience-policy.md` caps a request-path call at 2 s. Pat's rulings (2026-12-16):

1. Description writing moves off the request, in all three domains.
2. One call stays inline: the one that fills a required field of a new rank when the vision model left it out
   (a plant species' growth habit or life cycle, a spider family's hunting strategy). It runs only for a rank new to
   the catalogue, as today: an identification to a rank already catalogued makes no text-generation call at all.

## Goals

- A new parent rank is saved with the placeholder and described moments later, on a background thread, from EOL
  (lineage placement plus TraitBank facts, as `EolRankSource` reads them now), with the facts its text uses cited.
- The insects Redescribe button queues the same background work instead of describing inline.
- The app wires the real text generator under `naturalist.vision.provider`, routed through the `Resilience` facade.

## Non-goals

- Durability across a restart. Events are in-process (`InMemoryDomainEvents`); a rank queued when the app stops, or
  whose description failed, keeps the placeholder. It heals on the next identification to it or under it: each
  receiver also queues every catalogued rank of the identified lineage that still holds the placeholder, the identified
  rank included (a catalogued rank never receives the model's text). Insects also has the
  Redescribe button.
- Redescribe buttons for plants and arachnids (my call: the command each domain gains serves the worker; a button is
  one small follow-up per domain if wanted).
- Feature reuse for parent ranks' features (insects): the background write inserts them as written; dedup by value
  is a known gap already listed in `domains/insects/CLAUDE.md`.

## Approaches considered

- **Keep describing inline under a 30 s timeout.** Rejected by Pat: it breaks the request-path ceiling for every new rank.
- **Background everything, cut a rank whose required field is missing.** Rejected by Pat: identifications would land a
  rank shallower when the vision model omits the field.
- **Background the descriptions, keep only the required-field call inline (chosen).**

## The design

**Wiring (done on the branch, uncommitted).** `VisionConfiguration` selects `AnthropicTextGenerationService` or the
no-op by `naturalist.vision.provider`, refusing boot on a missing credential as vision does. The adapter wraps its HTTP
call in `resilience.timeout("textgeneration.enrichment")`. That strategy is registered as `UPLOAD`, 30 s (my call):
the same ceiling the identify request already waits for vision, and the class the policy gives a request-path call to
a vendor model; `docs/resilience-policy.md` gains Pat's ruling that the required-field text call is the one such
request-path text call. The background calls share the strategy; 30 s is inside their 60 s ceiling.

**The event.** Each domain gets one event, a `ValueObject` holding the set of its rank names to describe:
`InsectRanksToDescribe`, `PlantRanksToDescribe`, `ArachnidRanksToDescribe` (in each `<domain>-api`). A receiver
publishes it from `commit`, after the transaction, naming every new rank still holding the placeholder. Nothing is
published when there is none.

**The worker.** Each `<domain>-core` gains a `<Domain>DescriptionWorker` (`@DomainService`) that subscribes to its
event through `DomainEvents` at construction and calls `<Domain>Command.descriptions().describe(ranks)`. It runs on
its event's own lane, the `domain-events-<Event>` thread (one per event type, so a describe batch never delays
another event's delivery); a failure is noticed by `Subscriptions` (`handlerInvoke`, `Handling.SWALLOWED`) and the
ranks keep the placeholder.

**The command.** `DescriptionCommand.describe(Set<RankName>)`, batched end to end: one read of the ranks, one EOL
placement of their lineage, one `factsFor`, one writer call per rank, one write per rank, citations as today. A rank
that is gone, or no longer holds the placeholder, is skipped and counted (INFO); a rank the writer falls back on
keeps the placeholder and cites nothing. Insects replaces its single-rank `redescribe(rank)` with it and writes the
rank's features too, so a new parent rank keeps the field marks the in-request call gave it before. The typed
refusals (`RankNotCataloguedException`, `DescriptionNotAPlaceholderException`, `DescriptionNotWrittenException`) go:
nothing on a background thread answers them.

**The receivers.** `prepare` no longer calls the writer for descriptions; new parent ranks are built with the
placeholder. The required-field call stays: plants still describes a new species when the model gave no growth habit
or life cycle, arachnids a new family when it gave no hunting strategy, and that rank keeps the description that call
wrote, so it is not queued. Insects calls the text model in `prepare` no more.

**The button.** `InsectRedescribeController` checks the rank is catalogued and still the placeholder (it reads it
already), publishes `InsectRanksToDescribe` with that one rank, and says "The description is being written: refresh
in a moment."

## Left to the builder

Package placement of the events and workers, test shapes (a core test publishes through `DomainEvents.immediate()`),
the exact notice copy, and the per-domain CLAUDE.md updates.
