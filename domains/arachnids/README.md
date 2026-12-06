# Arachnids

Catalogs the arachnids of the garden (class Arachnida: eight legs, two body sections, no
antennae, never wings) as beneficial predators, keyed by **hunting strategy** (ambush,
active pursuit, web builder, burrow ambush) rather than the functional guild insects use.

Spiders lived in the insects domain until 2026-12-06, when they moved here. The design and
the move are written up in
[`2026-12-06-arachnids-domain-design.md`](../../docs/plans/2026-12-06-arachnids-domain-design.md).

## Modules

| Module | Holds |
|---|---|
| `arachnids-api` | Rank records (order, family, genus, species), `HuntingStrategy`, query and repository ports |
| `arachnids-core` | Query implementations and the catalog search contribution |
| `arachnids-repository-test` | Seed JSON, `TestEntitySource`s, in-memory mocks and the repository contracts |
| `arachnids-repository-rdbms` | Postgres + MyBatis adapters and `schema/arachnids.sql` |
| `arachnids-console` | Pages under `/arachnids` |

Photo identification still runs only in insects; routing a spider photo here is the next
piece of work.

## Learn more
- [organism-domain blueprint](../../docs/plans/organism-domain-blueprint.md)
- [insects](../insects/README.md) — the reference implementation
