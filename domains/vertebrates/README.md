# Vertebrates

Catalogs animals with a backbone. Today that is **birds** and **reptiles** (snakes, lizards and turtles); fish, mammals and
amphibians can join later as groups of their own.

Birds sit inside Reptilia on the tree of life, so the two share one domain. People look for them separately, so each has
its own list.

## Modules

| Module | Holds |
|---|---|
| `vertebrates-api` | Rank records (order, family, genus, species), the facts (diet, activity, nesting, venom, birth), query and repository ports |
| `vertebrates-core` | Query implementations, the rule for a fact found on a rank above, and the catalog search contribution |
| `vertebrates-repository-test` | Seed JSON, `TestEntitySource`s, in-memory mocks and the repository contracts |
| `vertebrates-repository-rdbms` | Postgres + MyBatis adapters and `schema/vertebrates.sql` |
| `vertebrates-test-context` | The domain's queries for other modules' tests |
| `vertebrates-console` | Pages under `/birds`, `/reptiles` and `/vertebrates` |

Its photos come from naturalists, who share them from their journals. It has no photo identification yet.

## Learn more
- [CLAUDE.md](CLAUDE.md) — the rules this model rests on
- [design](../../docs/plans/2026-12-29-vertebrates-domain-design.md)
- [organism-domain blueprint](../../docs/plans/organism-domain-blueprint.md)
- [insects](../insects/README.md) — the reference implementation
