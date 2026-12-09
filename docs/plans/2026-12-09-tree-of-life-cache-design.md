# Tree of life: a snapshot refreshed by events

Short design. Replaces the five-minute forest cache in `TreeOfLifeQueryImpl` (clades-core), PL-29 item 2.

## Intent

The tree read (`TreeOfLifeQuery`: trails, class intros, a clade's page) is asked several times on every page. Today it
keeps the whole forest (clades, EOL anchor lineages, references) for five minutes, so a change can show up five minutes
late, and the five minutes is a guess. Pat wants the tree loaded once at startup and rebuilt when something that
affects it changes, with reads that never wait on a rebuild, so the app does not lock up under load.

## Goals

- The tree is built at startup and is always there: an empty database gives an empty tree, not a 500
  (settles PL-29 item 5).
- A change that affects the tree is published as an event, and the tree is rebuilt from it. No timer.
- Readers never block: they answer from the current snapshot while a new one is built.
- The tree caches structure only. References are read per view.

## Non-goals

- More than one app instance. The bus is in-process; a second instance needs a different transport (below).
- A general event-sourcing or audit mechanism. The bus carries "something changed" signals, nothing more.
- Caching EOL beyond the clades' anchor lineages, or anything from TraitBank.

## Approaches

1. **A hand-built in-process bus (chosen).** A small port in `kernels/framework` with an in-memory adapter. No new
   infrastructure. It cannot hear the EOL importer, a separate process, so an admin action stands in for that event.
2. **RabbitMQ.** A broker container, a new credential, and importer code to publish. Too much machinery for one
   listener in one instance; reconsider when there are several instances or several listeners.
3. **Postgres `LISTEN/NOTIFY`.** A real cross-process event over the database we already run, at the cost of a
   long-lived connection with reconnect handling. The likely transport once there are several instances, swapped in
   behind the same port.

Pat chose 1 (2026-12-09), with the bus kept small enough that changing transport is one adapter.

## Design

**The bus.** A port in `kernels/framework` (name the builder's call; `DomainEvents`) with `publish(event)` and
`subscribe(eventType, handler)`. An event is a small record implementing a marker type: `CladesChanged` (clades-api) and
`EolHierarchyChanged` (eol-api). The in-memory adapter delivers on one background thread, so a publisher never waits
for a handler, and a handler's failure is noticed (`noticeError`) and does not reach the publisher. Under Spring it is a
`@DomainService` singleton; the dynamic test contexts provide one per graph (it is an outside-world port), delivering
synchronously so tests stay deterministic.

**Publishers.**
- `CladeCommandImpl.save` publishes `CladesChanged` after `saveTransaction.execute` returns. `execute` is the
  transactional boundary, so the save has committed by then. If a caller ever wraps `save` in an outer transaction,
  the event would precede that commit; there is no such caller, and the design notes it rather than adding a commit
  hook.
- An admin action, "Refresh tree of life" on an admin page, publishes `EolHierarchyChanged`. The EOL runbook says to
  press it (or restart the app) after `eol-importer promote` and `rollback`. The seeder and migrations run before the
  app starts, so startup covers them.

**The tree.** `TreeOfLifeQueryImpl` holds an immutable snapshot (today's `CladeForest` without references: the valid
`CladeInfo`s, the batched anchor lineages, and the parent, children and trail indexes) in an `AtomicReference`.
- Built at startup, after the app's context is up. Until the first build finishes, reads answer from an empty tree.
- On `CladesChanged` or `EolHierarchyChanged`, one refresher builds a new snapshot off to the side and swaps it in with
  a single reference write. Readers read the reference once per call and never lock.
- Readers never wait. A build already running absorbs events that arrive concurrently (a dirty flag): one more build
  at most. On the app's bus events are delivered one by one, so sequential events each rebuild on the bus thread.
- A failed rebuild is noticed and leaves the current snapshot in place.
- The snapshot is complete per build: trails are computed while it is built, not lazily on first read, so nothing in
  it mutates after the swap.

**References per view.** `getByName` and the class intros gather the clade names they show in full and read their
references in one batched call, then dress those steps. One select per view, so the N+1 gate stays satisfied, and
references are never stale.

## Constraints

- Observability standards apply: the build counts invalid clades and lineages at WARN and leaves them out (J4, as
  today); the bus notices a handler failure.
- The N+1 gate: one page selects the snapshot zero times and references once.
- `kernels/framework` stays free of Spring; the Spring wiring is the adapter's.
- No new third-party dependency.

## Left to the builder

- Names of the port, adapter and events; which admin page carries the refresh action.
- How startup triggers the first build (a startup event published by the app, or the adapter's own start).
- Tests: a rebuild swaps in a new snapshot; a read during a rebuild answers from the old one without waiting; a burst
  of events coalesces; a failed rebuild keeps the old snapshot; a save publishes `CladesChanged`.

## As built

- The port has `outline(CladeName)` for trails and class intros: structure only, no select. `getByName` is used only on
  clade detail pages, and reads the references of the steps it shows in one batched read.
- The first build is synchronous, in the constructor. A failure leaves an empty tree.
- An empty tree is a bare root (`life`) with no children.
- Readers never wait. A build already running absorbs events that arrive concurrently (one more build at most). On the
  app's bus events are delivered one by one, so sequential events each rebuild on the bus thread.
- Class intros read no references.
