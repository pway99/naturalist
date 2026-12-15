# ADR-022: Entity Identity — `NamedEntity` (slug) and `Entity` (UUIDv7), Unified `Named<KEY>` Port

> [rationale](rationale/ADR-022-entity-identity-unified.md)

**Status:** Accepted, amended 2026-12-14. **Supersedes:** ADR-005, ADR-021.

### Rule 1 — Two identity branches over one port

```
Named<KEY>                                — data-layer port; key()
├─ NamedEntity<NAME extends EntityName>   — name(); a kebab-case natural-key slug
└─ Entity<ID extends EntityId>            — id();   a surrogate UUIDv7
```

- A record with a natural key is a `NamedEntity`; one without (events, observations, measurements) is an `Entity`.
- `EntityRepository`, `EntityQuery` and `TestEntitySource` bind once on `Named<KEY>` and serve both branches.
- No domain record carries a `PersistenceId` or a `Long` id. A numeric key is adapter-internal.

### Rule 2 — UUIDv7, from the kernel

- `EntityId.isValid()` requires `version() == 7`.
- Ids come from `EntityId.newUUID()` through each subtype's `create()`. `UUID.randomUUID()` is forbidden.
- An `Entity` JSON fixture carries `"id"`; a `NamedEntity` fixture carries `"name"` and no `"id"`.

### Rule 3 — Cross-domain references

- A `NamedEntity` is referenced across domains by its `EntityName`.
- **Amendment 1 (2026-12-14):** an `EntityId` is a typed value in `domains/identifiers`, and any domain may
  hold it, as it may hold an `EntityName` (Pat, 2026-12-14; first case `ZoneId`). Each domain stores it in a
  plain `UUID` column, a soft reference with no FK. An `Entity` is never referenced by a raw `UUID`.

### Scope

Every domain and kernel record.
