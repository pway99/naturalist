# Run the full stack in Docker

This runs the packaged app with its own Postgres and image storage, shaped like production. It needs
only Docker, not Java or Maven. It doesn't touch the standing test database on port 5432.

## Start it

```bash
deploy/create-secrets.sh
```

Vision identification is on, so the stack also needs the model credential, which the script can't
generate. Put it alone in `secrets/model-credential`, readable by the container:

```bash
printf '%s' '<the model credential>' > secrets/model-credential && chmod 644 secrets/model-credential
```

Compose won't start the stack until that file exists.

```bash
docker compose up --build -d
```

The first build downloads every Maven dependency and takes several minutes.

| What | Where |
|---|---|
| The app | <http://localhost:8080> |
| Mail it sends, including verification links | <http://localhost:8025> |
| Postgres | `localhost:5433`, database and user `naturalist` |
| Prometheus | <http://localhost:9090> |
| Alertmanager | <http://localhost:9093> |

Sign in to the admin pages as `admin`, with the password in `secrets/admin-credential`. Set
`NATURALIST_ADMIN_USERNAME` to use another name.

## What each file does

| File | Purpose |
|---|---|
| `Dockerfile` | Builds the `app` and `db-init` images from source |
| `compose.yaml` | The deployment itself: `db`, `db-init`, `app` and `egress-proxy`, with no published ports |
| `compose.override.yaml` | Local only, loaded automatically: published ports, a mail catcher, the challenge in journal-only mode, and vision identification |
| `compose.production.yaml` | Production only: real mail, the real challenge, and `cloudflared` |
| `deploy/create-secrets.sh` | Generates the local secrets in `secrets/`, which git ignores |
| `deploy/prometheus/` | What Prometheus scrapes, the alert rules, and their tests |
| `deploy/alertmanager/` | Where alerts go, locally and in production |
| `deploy/egress-proxy/` | The app's only way out: the Squid allowlist, its start script, and `check.sh` to prove it (ADR-029) |

## Outbound access

`app`, `db` and `db-init` sit on the `internal` network, which has no route out. The app's HTTPS
calls go through `egress-proxy`, which tunnels only to the hosts in
`deploy/egress-proxy/squid.conf.template` and logs each request:

```bash
docker compose logs egress-proxy | grep -E 'TCP_(TUNNEL|DENIED)'
```

A call to a new outside host fails with a `TCP_DENIED/403` line there. To allow it, add the host to
the template and to the table in ADR-029, then `docker compose up -d egress-proxy`. Check the
allowlist with `deploy/egress-proxy/check.sh`.

## Database initialization

The `db-init` service runs `DeploymentDbInitializer` on every start, before the app. What it does
depends on the database:

| The database | Result |
|---|---|
| Is empty | Creates every schema with no `DROP` statements, loads the public catalog and its photos, and records completion in `deployment_initialization` |
| Is already initialized, and its columns match the schema files | Changes nothing and exits successfully |
| Is already initialized, but its columns differ from the schema files | Refuses, names every missing, different or unexpected column, changes nothing, and stops the app from starting |
| Has tables but no completion record | Refuses, changes nothing, and stops the app from starting |

It loads chemistry, library, the curated clades, plants, insects, arachnids and the usage budgets. The plants and insects load
includes the seed field observations, because catalog photos hang off them. It loads no accounts,
naturalists, garden, zone, sensor, ecology or soil records, so those tables start empty.

It doesn't apply later schema changes, because the project has no migration tool yet. A changed
schema needs a manual change to an existing database. Until that change is made, `db-init` refuses and
the app doesn't start, so the drift shows up as one error at startup instead of a SQL failure on every
page that reads the changed table. To compare, `db-init` builds the declared schema in a scratch
`naturalist_expected` schema inside a transaction that it always rolls back.

If initialization fails partway, the database has tables but no record, so later starts refuse. On a
database with nothing worth keeping, start again with the reset below.

## Moving the spiders to arachnids (one-off)

A database initialized before the arachnids domain holds the spiders in the insect tables, and the
first start of a version with arachnids refuses: `db-init` reports the `arachnid_*` columns as
missing. Move them once, before that start. Run every command from the checkout of the new version,
and add the same `-f` files you start the stack with (in production, `-f compose.yaml -f
compose.production.yaml`).

The SQL step is one transaction. It finds the whole `araneae` subtree by query, so it also moves
spiders that vision identifications added, with their observations, candidates and photos. It
refuses and changes nothing if a feature assignment, functional role, life stage, library citation or
mismatched photo refers to a spider, or if a spider family has no known hunting strategy (only
`thomisidae`, `lycosidae`, `araneidae` and `salticidae` have one). The error names each reason. It
adds the arachnids seed's other taxa where the database has none of that name (the families
`lycosidae`, `araneidae` and `salticidae`; the orders `opiliones`, `pseudoscorpiones` and
`mesostigmata`; the genera `argiope`, `pardosa` and `phidippus` and one species of each), logs an
`added from the arachnids seed: ...` line counting them, and logs a
`dropped, ...` line counting the insects-only rows it leaves behind (supporting plants, habitat
zones and layers, protected stages).

1. Stop the app and the database:

   ```bash
   docker compose stop app db
   ```

2. Back up the database and photo volumes into `temp/`:

   ```bash
   docker compose run --rm --no-deps --user root -v "$PWD/temp:/backup" --entrypoint tar db czf /backup/db-data-before-arachnids.tgz -C /var/lib/postgresql/data .
   ```

   ```bash
   docker compose run --rm --no-deps --user root -v "$PWD/temp:/backup" --entrypoint tar db-init czf /backup/images-before-arachnids.tgz -C /data/images .
   ```

3. Start the database alone and run the SQL step, keeping its output:

   ```bash
   docker compose up -d db
   ```

   ```bash
   docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-06-move-spiders-to-arachnids.sql > temp/move-spiders.log 2>&1
   ```

   Read `temp/move-spiders.log`. A successful run ends with `DO`, after a `moved: ...` line and a
   `move-photo <name>` line per moved photo. An `ERROR` line means nothing was changed. It lists the
   reasons. Settle them, or ask, and run this step again.

4. Check the photos the SQL step named, before moving any. This moves nothing:

   ```bash
   docker compose run --rm --no-deps -v "$PWD/deploy/migrations:/migrations:ro" -v "$PWD/temp:/work:ro" --entrypoint sh db-init /migrations/2026-12-06-move-spider-photos.sh --check /data/images /work/move-spiders.log
   ```

   It refuses unless the log shows the SQL step committed (no `ERROR` line, and `DO` last). Then it
   names every photo or tile missing from `insects/` and every target already in `arachnids/`. A
   `Missing: no tile` line alone is safe to go past: the photo moves without it, and `db-init`
   writes the tile on the next start.

5. Move the photos from `insects/` to `arachnids/`, each photo and then its tile:

   ```bash
   docker compose run --rm --no-deps -v "$PWD/deploy/migrations:/migrations:ro" -v "$PWD/temp:/work:ro" --entrypoint sh db-init /migrations/2026-12-06-move-spider-photos.sh /data/images /work/move-spiders.log
   ```

   It checks every name again first and moves nothing if a photo is missing or a target already
   exists. It prints `moved <name>` after each photo and its tile.

   **If step 4 or 5 refuses**, the database has already moved and only the files are left: fix
   forward. Do not run the SQL step again; it refuses with `Nothing to move: ... (already moved?)`
   and changes nothing. Settle each named file by hand and rerun the refusing step. A photo or tile
   missing from `insects/` is restored from the images backup, and an `arachnids/` file that should
   not be there is moved aside. In a shell from `docker compose run --rm --no-deps -v "$PWD/temp:/backup:ro" --entrypoint sh db-init`,
   restore one name from the backup with
   `tar xzf /backup/images-before-arachnids.tgz -C /data/images ./insects/<name> ./insects/tiles/<name>`
   (leave out the tile when the backup has none). Restore both backups (below) only to undo the
   whole move.

   **If a move fails midway** (an `mv` error), the script stops. The names with a `moved` line are
   done. Rerunning refuses because their targets now exist, so finish the rest by hand. For each
   name in the log without a `moved` line, move `/data/images/insects/<name>` to
   `/data/images/arachnids/<name>` and `/data/images/insects/tiles/<name>` to
   `/data/images/arachnids/tiles/<name>`, skipping whichever is already there. For the name that
   failed, the photo may have moved and its tile not. Get a shell for this with
   `docker compose run --rm --no-deps --entrypoint sh db-init`.

6. Start the new version:

   ```bash
   docker compose up -d
   ```

   `docker compose logs db-init` must say the database matches the schema. If it reports drift, stop
   and investigate.

To undo after step 3 committed, stop the stack, then restore both volumes from the backups with
`docker compose run --rm --no-deps --user root -v "$PWD/temp:/backup" --entrypoint sh <service> -c
'rm -rf <mount>/* && tar xzf /backup/<file> -C <mount>'`. Use `db` with `/var/lib/postgresql/data`, and
`db-init` with `/data/images`. Then start the old version.

## Adding the EOL hierarchy (one-off)

A database initialized before the EOL hierarchy has no `eol_hierarchy` schema, and the first start of
a version that includes it refuses: `db-init` reports the `eol_hierarchy.*` columns as missing. Run
the migration once, before that start, from the checkout of the new version, with the same `-f` files
you start the stack with. It is one transaction, creates only the schema `eol_hierarchy` with its
empty tables and indexes, drops nothing, and is safe to run twice.

```bash
docker compose up -d db
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-09-add-eol-hierarchy.sql
```

A successful run ends with `COMMIT`. Then start the new version:

```bash
docker compose up --build -d
```

`docker compose logs db-init` must say the database matches the schema. If it reports drift, stop and
investigate. The tables start empty; the EOL importer fills them.

After `eol-importer promote` or `rollback`, the running app still holds the tree it built before. Press
Refresh tree of life on `/admin/catalog`, or restart the app.

If the app started while the database was unreachable, the tree is empty for about a minute: the app retries the build
once. If the database is still unreachable then, the tree stays empty until Refresh tree of life is pressed (or the app
restarts).

## Adding the EOL traits (one-off)

A database initialized before the EOL traits (TraitBank) has no `eol_traits` schema, and the first
start of a version that includes them refuses: `db-init` reports the `eol_traits.*` columns as
missing. Run the migration once, before that start, from the checkout of the new version, with the
same `-f` files you start the stack with. It is one transaction, creates only the schema
`eol_traits` with its empty tables and index, drops nothing, and is safe to run twice.

```bash
docker compose up -d db
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-10-add-eol-traits.sql
```

A successful run ends with `COMMIT`. Then start the new version:

```bash
docker compose up --build -d
```

`docker compose logs db-init` must say the database matches the schema. If it reports drift, stop and
investigate. The tables start empty; the EOL importer fills them. The nightly `pg_dump` leaves
`eol_traits*` out, as it does `eol_hierarchy*`: the importer rebuilds both.

### Loading a TraitBank release

The importer reads the CSV set the export step writes from the Neo4j dump
(`apps/eol-importer/src/main/neo4j/README.md`); it never talks to Neo4j and downloads nothing. Build it
once, from the checkout:

```bash
mvn -pl apps/eol-importer -am package -DskipTests
```

The EOL data (dumps, the Neo4j store, the CSV exports, `eol-resources.json` and the licences file) lives
outside the repo, in `~/dev/eol-data`; none of it is committed. Then load the set into `eol_traits_next`,
against the stack's database. `--archive` is the dump as
downloaded from Zenodo and `--md5` its md5 on the Zenodo record: the importer digests the archive and
checks the md5 the export wrote into `source.txt`, and refuses on either mismatch. `--resources` is
EOL's `resources.json`, saved from eol.org; `--licences` (optional) is the licences file, tab-separated
with the columns `resource_id`, `licence`, `origin` (`ZENODO` or `CURATED`) and optionally
`zenodo_record` and `note`. A resource it does not name is loaded as `unknown`, origin `NONE`.

```bash
java -Dnaturalist.db.url=jdbc:postgresql://localhost:5433/naturalist -Dnaturalist.db.username=naturalist \
  -Dnaturalist.secrets.directory=secrets \
  -jar apps/eol-importer/target/eol-importer-1.0.0-SNAPSHOT-jar-with-dependencies.jar \
  traits load --archive ~/dev/eol-data/download-neo4j-2026-06/graph.db-20260626-170239-neo4j-v5.2.30.dump \
  --md5 464bf234fe5170d42d5a726c71d91a95 --dir ~/dev/eol-data/export-2026-06-26 \
  --snapshot 2026-06-26 --zenodo-record 22927080 --release-licence cc-by-4.0 \
  --resources ~/dev/eol-data/eol-resources.json
```

It changes nothing live, writes `temp/eol-import/traits-2026-06-26-report.md` (rejections by reason and
resource, licences, pages missing from the hierarchy, the difference from the live release) and ends
with `Read the report, then promote.` A load refused by its structure checks leaves its report; any
refused or failed load leaves no `eol_traits_next`. The load uses the server's own memory settings, so it
fits the database container's 512 MB cap: large sorts spill to temporary files on disk. Read the report: on the June 2026 dump expect about 19.64M records imported and
3.87M rejected, mostly `no-page`, `no-resource` and `no-predicate`, and `unreadable` no more than about
16k. If a count is far off, stop and look. Then, with the same `java -D… -jar …` prefix:

```bash
… traits promote        # eol_traits becomes eol_traits_previous, eol_traits_next becomes eol_traits
… traits rollback       # the same renames the other way
… traits drop-previous  # frees the space once the new release is trusted
```

Trait reads are not cached, so the running app sees a promoted release at once.

### Adding the index on the page a trait names (one-off)

This version serves the clues, which ask which records name an organism (who eats it, who visits it). A database whose
`eol_traits` was loaded by an importer older than this change has no index for that read. This migration is required
before the first start of this version. Run it with the same `-f` files you start the stack with. It adds the index
`trait_object_page`, changes no data, and is safe to run twice. It reads the whole `trait` table once, and the running app
can keep reading meanwhile.

```bash
docker compose up -d db
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-30-eol-trait-object-index.sql
```

A successful run prints `NOTICE:  trait_object_page is in place` and ends with `DO`. Without the index each
lookup reads the whole table: it times out, the app says it could not load the clues, and the reads load the database.
`db-init` does not report a missing index: it compares columns, not indexes.

A release loaded by this version's importer has the index already. After a `traits rollback` to a release without it, the
migration is required again: run it at once.

A database seeded before this change, other than through `2026-12-29-add-vertebrates.sql` as it is now, may lack the EOL pages
of the nine bird orders. The backfill cannot place them, because EOL's imported tree does not hold them. This fills those
that are missing, from `vertebrate-orders.json`, and changes nothing when run again:

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 <<'SQL'
UPDATE vertebrate_order o SET eol_page_id = p.page
FROM (VALUES ('apodiformes', '8020'), ('passeriformes', '1596'), ('columbiformes', '7976'), ('piciformes', '1592'),
             ('strigiformes', '696'), ('accipitriformes', '2942901'), ('charadriiformes', '2917972'),
             ('galliformes', '7589'), ('anseriformes', '8024')) AS p (name, page)
WHERE o.name = p.name AND o.eol_page_id IS NULL;
SQL
```

## Insect clade placements (one-off)

Insect genera now carry the clade their tree-of-life trail is anchored on, a placement the insects
console used to hold in code. A database initialized before it keeps the older placements: pages
still work, but nine genera show a shallower trail. The schema is unchanged, so `db-init` does not
refuse. Run the update once, against the running database, from the checkout of the new version. It
is one transaction, touches only `insect_genus.placed_in`, skips a genus the database does not hold,
and changes nothing when run again.

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-08-insect-clade-placements.sql
```

## Adding the clades (one-off)

A database initialized before the clades domain has no `clade`, `clade_lower_boundary` or
`clade_reference` table, and the first start of a version that includes clades refuses: `db-init`
reports their columns as missing. Run the migration once, before that start, from the checkout of the
new version, with the same `-f` files you start the stack with. It is one transaction: it creates the
three tables and their indexes, inserts the 32 curated clades with their lower boundaries and
references, and touches no other table. It refuses, changing nothing, when any clade table already
exists, so a second run fails with `Refusing to add the clades`.

```bash
docker compose up -d db
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-08-add-clades.sql
```

A successful run prints `NOTICE: added 32 clades, 17 lower boundaries, 10 references` and ends with
`DO`. Then start the new version:

```bash
docker compose up --build -d
```

`docker compose logs db-init` must say the database matches the schema. If it reports drift, stop and
investigate. The clade pages and trails read EOL's tree, so they show each clade on its own until the
EOL importer has filled `eol_hierarchy` (above).

## Adding the vertebrate clades (one-off)

A database initialized before 2026-12-29 lacks the clades `vertebrata`, `reptilia`, `dinosauria`, `aves` and
`serpentes`, which the birds and reptiles are placed by. The app starts without them, since no table changes, but their
clade pages answer "not found". Run the migration once, with the same `-f` files you start the stack with. It adds the
five rows or, when one of them is already there, refuses with `Refusing to add the vertebrate clades` and changes nothing.

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-29-add-vertebrate-clades.sql
```

A successful run prints `NOTICE: added 5 vertebrate clades` and ends with `DO`. Restart the app, since it reads the
clades when it starts:

```bash
docker compose restart app
```

## Adding the vertebrates (one-off)

A database initialized before 2026-12-29 has no vertebrates tables, and the first start of a version that has them
refuses: `db-init` reports their columns as missing. First add the clades (the section above). Then run this migration
once, before that start, from the checkout of the new version, with the same `-f` files you start the stack with. It
creates the tables, loads the 26 birds and reptiles with their sources, and adds them to the search. It refuses with
`Refusing to add the vertebrates` and changes nothing when the tables or a citation already exist, or when the clades are
missing.

Once it has run, a version without the vertebrates no longer starts: it refuses a search view holding a domain it does not
know (`RdbmsCatalog.refuseUnregisteredTypes`). One that is already running keeps working until it restarts, so start the
new version straight after.

```bash
docker compose up -d db
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-29-add-vertebrates.sql
```

A successful run prints `NOTICE: added 26 vertebrate species` and ends with `DO`. If the new version also shares
vertebrate photos (it has `deploy/migrations/2026-12-29-add-vertebrate-photos.sql`), run the next section's migration too
before starting it. Then start the new version:

```bash
docker compose up --build -d
```

## Adding the vertebrates' photos (one-off)

A database with the vertebrates but without their sightings and photos makes `db-init` refuse, reporting the tables as
missing. Run this once, after the vertebrates' own migration and before the first start of the version that needs it. It
creates three empty tables, or refuses with `Refusing to add the vertebrate photos` and changes nothing.

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-29-add-vertebrate-photos.sql
```

A successful run prints `NOTICE: added the vertebrate sightings and photos tables` and ends with `DO`.

## Correcting the armour text and the mimics (one-off)

A database initialized before 2026-12-30 lacks four columns of `insect_life_stage`, and the first start of a version that
has them refuses: `db-init` reports them as missing. Run the migration once, before that start, from the checkout of the new
version, with the same `-f` files you start the stack with. It adds the columns, writes the short text that explains the
pipevine swallowtail's armour, and replaces one sentence about mimics on the swallowtail's page and one on the California
pipevine's. A text somebody has edited is left alone and named. A second run changes nothing.

If the [catalogue text catch-up](../plans/2026-12-30-catalogue-text-catch-up-plan.md) is still to be run, run that first: it
knows a text by its exact old words.

Once it has run, the previous version's `db-init` refuses the new columns, so an app that is running keeps running but
does not start again. Build and start the new version straight after.

```bash
docker compose up -d db
```

Take a dump first:

```bash
docker compose exec -T db pg_dump -U naturalist -d naturalist > temp/before-armour-text.sql
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-30-armour-text-and-mimics.sql
```

A successful run prints a `NOTICE` such as `3 texts updated, 0 already right, 0 not found` and ends with `DO`. The first two
numbers add up to 3 (after the text catch-up, some are already right), and nothing is "not found". Then start the new version:

```bash
docker compose up --build -d
```

To go back, restore the dump `temp/before-armour-text.sql` as in "Giving zones an owner" and start the previous version again.

## Adding the life-stage compounds (one-off)

A database initialized before the relationship graph has no `insect_life_stage_chemistry_compound`
table, and the first start of a version that draws the graph refuses: `db-init` reports its columns as
missing. Run the migration once, before that start, from the checkout of the new version, with the
same `-f` files you start the stack with. It is one transaction: it creates the table and inserts the
compounds the pipevine swallowtail's four stages store (aristolochic acids I and II, each stage found
by its name), and touches no other table. It refuses, changing nothing, when the table already exists,
so a second run fails with `Refusing to add the life-stage compounds`.

```bash
docker compose up -d db
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-13-add-life-stage-chemistry-compounds.sql
```

A successful run prints `NOTICE: added 8 life-stage compounds` and ends with `DO`. Then start the new
version:

```bash
docker compose up --build -d
```

`docker compose logs db-init` must say the database matches the schema. If it reports drift, stop and
investigate.

## Metrics and alerts

Prometheus reads `/actuator/prometheus` from the app's management port, 8081, over the private
Compose network. Only `health` and `prometheus` are exposed there. The public port refuses every
actuator path, and the host can't reach 8081 because nothing publishes it.

Violations are on `naturalist_invariant_check_total`. Try this in the Prometheus UI:

```promql
sum by (name) (naturalist_invariant_check_total{outcome="violated"})
```

Locally, alerts arrive in Mailpit. `ChallengeOff` always fires after about 5 minutes, because the
local stack runs the challenge in journal-only mode, so that email shows the whole path works. To see a
rate-limit alert, send about 15 failed logins within a minute.

Free space is on `disk_free_bytes` and `disk_total_bytes`, one series per watched `path`
(`/data/images`, and `/data/database`, the database volume mounted read-only into the app).
On one disk both paths report the same numbers, so the storage alerts fire for both together.

Test the rules after changing them:

```bash
docker run --rm -v "$PWD/deploy/prometheus:/rules:ro" -w /rules --entrypoint promtool prom/prometheus:v3.16.0 test rules alerts.test.yml
```

Prometheus keeps 30 days of data, up to 1 GB.

## Stop and reset

Stop the stack and keep the data:

```bash
docker compose down
```

Stop the stack and **delete its database, photos and metrics**:

```bash
docker compose down -v
```

## Differences from production

- The bot challenge passes everything, because the real one needs the vendor's widget on the real
  hostname. Never use `compose.override.yaml` in production.
- Mail stops at Mailpit, and there is no Cloudflare edge or tunnel.
- `app` and `db` also join the `default` network, because Docker publishes no port for a container on
  an internal network alone. HTTPS still goes through `egress-proxy`, but the app has a direct route
  out, so `check.sh` reports the "no direct route out" and "outside names do not resolve" checks as
  failed. Mail goes straight to Mailpit, not through the proxy.
- Alerts stop at Mailpit, and the heartbeat goes nowhere. Production sends the heartbeat to an outside
  check, which reports the host dying.
- There is no Grafana in either: it needs at least 512 MB, and the Prometheus UI covers the queries.

## Never publish the app's port in production

Tomcat trusts forwarded client addresses from private-range peers, and a published port reaches the
app from the Docker gateway, which is a private address. On a public host, a caller could then forge
their address and dodge the rate limits. That's why `compose.yaml` publishes nothing and the
override binds to `127.0.0.1` only.

Never point the tunnel at port 8081 either: it serves metrics to anyone who can reach it.

## Adding the zone catalogue (one-off)

A database initialized before the zone catalogue has no `zone_info` or `sub_zone` table, and the first
start of a version that composes it refuses: `db-init` reports their columns as missing. Run the
migration once, before that start, from the checkout of the new version, with the same `-f` files you
start the stack with. It is one transaction: it creates the two empty tables and touches no other. It
refuses, changing nothing, when either table already exists, so a second run fails with `Refusing to add
the zone catalogue`. Add the zones and sub-zones afterwards as data.

```bash
docker compose up -d db
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-13-add-zones.sql
```

A successful run prints `NOTICE: added the zone catalogue tables` and ends with `DO`. Then start the new
version:

```bash
docker compose up --build -d
```

## Giving zones ids (one-off)

A database initialized before zones had ids keys its zones by `zone_info.name`, and the first start of a
version that keys them by `zone_id` refuses: `db-init` reports `zone_info.zone_id` and `zone_info.title` as
missing and the old `name` and `zone_name` columns as unexpected. Run the migration once, before that start,
from the checkout of the new version, with the same `-f` files you start the stack with. It is one
transaction. It gives `zone_info` a `zone_id` and a `title` and drops its `name`: `backyard` becomes
`Backyard` with id `019b1beb-d900-7886-8348-4914a9e51501`, `box-1` becomes `Box 1` with id
`019b1beb-d901-7ad3-b8dc-75b4353ceaf1`, and any other zone gets a fresh UUIDv7 and its name with hyphens
turned to spaces and the first letter capitalised. In `sighting`, `stakeout`, `planting`,
`soil_profile_info`, `sensor` and `sensor_reading` it replaces `zone_name` with `zone_id`, filled from the
zone the name named, and recreates their indexes and checks. It refuses, changing nothing, when
`zone_info.zone_id` already exists (a second run fails with `zone_info.zone_id already exists`), when one of
those seven tables is missing, or when a `zone_name` in the six names no zone (the error lists each table's
unknown names; fix or remove those rows, then run it again).

Unlike the migrations above, this one removes columns the old version reads, so stop a running app first;
left running, it fails on every zone read the moment the migration commits.

```bash
docker compose stop app
```

```bash
docker compose up -d db
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-14-zone-ids.sql
```

A successful run prints `NOTICE: gave N zones ids` (N is the number of zones) and ends with `DO`. Then start
the new version:

```bash
docker compose up --build -d
```

## Giving zones an owner (one-off)

A database initialized before zones had owners has no `zone_info.owner_name` or `zone_info.sharing`, no `zone_share` or
`zone_photo` table, and a `zone_info.title` column the new version calls `name`; the first start of a version that
reads them refuses: `db-init` reports those columns and tables as missing. Run the migration once, before that start,
from the checkout of the new version, after the zone ids migration above. It is one transaction. It renames
`zone_info.title` to `name`, adds `owner_name` and `sharing`, makes a zone's name unique per owner whatever its case, and
creates `zone_share` and `zone_photo` with its index. Every existing zone is given to the naturalist you name and shared
with `EVERYONE`. It refuses, changing nothing, when the owner is empty (`-v owner=`), when the owner is not a naturalist, or when
`zone_info.owner_name` already exists (a second run fails with `zone_info.owner_name already exists`). Leaving `-v owner` out entirely fails at the first statement under `ON_ERROR_STOP`; either way nothing changes.

Unlike the additive migrations above, this one renames a column the old version reads, so stop a running app first;
left running, it fails on every zone read the moment the migration commits.

```bash
docker compose stop app
```

```bash
docker compose up -d db
```

Take a dump first, so the migration can be undone:

```bash
docker compose exec -T db pg_dump -U naturalist -d naturalist > temp/before-zone-ownership.sql
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -v owner=<your naturalist name> -f - < deploy/migrations/2026-12-15-zone-ownership.sql
```

A successful run prints `NOTICE: gave N zones an owner` (N is the number of zones) and ends with `DO`. Then start the
new version:

```bash
docker compose up --build -d
```

If the new version fails to start, put the database back as the dump holds it and start the previous version again.
Drop and re-create the database from the `postgres` database, since you cannot drop the one you are connected to:

```bash
docker compose stop app
docker compose exec -T db psql -U naturalist -d postgres -c 'DROP DATABASE naturalist' -c 'CREATE DATABASE naturalist'
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < temp/before-zone-ownership.sql
```

## Adding the sensors (one-off)

A database initialized before the sensors have no `sensor` or `sensor_reading` table, and the first
start of a version that composes them refuses: `db-init` reports their columns as missing. Run the
migration once, before that start, from the checkout of the new version, with the same `-f` files you
start the stack with. It is one transaction: it creates the two empty tables and their indexes and touches no
other. It refuses, changing nothing, when either table already exists, so a second run fails with `Refusing
to add the sensors`. Add the sensors and their readings afterwards as data.

```bash
docker compose up -d db
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-13-add-sensors.sql
```

A successful run prints `NOTICE: added the sensors tables` and ends with `DO`. Then start the new
version:

```bash
docker compose up --build -d
```

## Adding the ecology log (one-off)

A database initialized before the ecology log has none of its ten tables (`sighting`, `sighting_participant`,
`sighting_interaction`, `sighting_candidate`, `sighting_photo`, `watch`, `watch_found`, `story`, `story_sighting`,
`story_watch`), and the first start of a version that composes it refuses: `db-init` reports their columns as
missing. Run the migration once, before that start, from the checkout of the new version, with the same `-f` files
you start the stack with. It is one transaction: it creates the empty tables and their indexes and touches no other.
It refuses, changing nothing, when any of them already exists, so a second run fails with `Refusing to add the
ecology log`. The log is each naturalist's own, so it starts empty.

```bash
docker compose up -d db
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-13-add-ecology.sql
```

A successful run prints `NOTICE: added the ecology log tables` and ends with `DO`. Then start the new
version:

```bash
docker compose up --build -d
```

## Watches become stakeouts (one-off)

A database the ecology log migration built has the tables `watch`, `watch_found` and `story_watch`. The version that
renames a watch to a stakeout reads `stakeout`, `stakeout_find` (each find now has an id of its own) and
`story_stakeout` instead, and its first start refuses: `db-init` reports their columns as missing. Run the migration
once, before that start, from the checkout of the new version. It is one transaction: it drops the three watch tables
and creates the three stakeout tables, empty, with their indexes, and touches no other table. It carries no rows over,
so it refuses, changing nothing, unless all three watch tables exist and are empty: a database that has recorded a
watch fails with `Refusing to replace the watch tables: ... hold(s) rows`, and a second run fails with `Refusing to
replace the watch tables: ... do(es) not exist`.

```bash
docker compose up -d db
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-14-watch-to-stakeout.sql
```

A successful run prints `NOTICE: replaced the watch tables with the stakeout tables` and ends with `DO`. Then start
the new version:

```bash
docker compose up --build -d
```

## Moving to the photo store (2026-12-16)

A database built before the photo store keeps each photo as a file of its own: a sighting photo in the `ecology`
image space, a zone gallery photo in `zone`, a catalogue image in `insects`, `plants` or `arachnids`, each row naming
its file in `resource_name`. The version with the photo store stores every photo once, in the `photos` space, with a
row in the new `photo` table, and the five tables (`sighting_photo`, `zone_photo`, `insect_image`, `plant_image`,
`arachnid_image`) refer to it by `photo_id`. Its first start refuses until this move is done: `db-init` reports the
`photo` columns and every `photo_id` as missing and every `resource_name` as unexpected.

The move is three SQL scripts, then `PhotoMigration`, a one-off main in the `db-init` image, then two scripts this
version also needs:

1. `2026-12-16-photos.sql` creates the empty `photo` table.
2. `2026-12-16-journal-zone-photo-ids.sql` gives `sighting_photo` and `zone_photo` a `photo_id`.
3. `2026-12-16-organism-image-photo-ids.sql` does the same for `insect_image`, `plant_image` and `arachnid_image`.
4. `PhotoMigration` moves the files, writes the photo rows and fills `photo_id`. Then it drops `resource_name` and sets
   `photo_id NOT NULL`, so the tables match the schema files.
5. `2026-12-17-sighting-photo-share.sql` adds a sighting photo's seven `share_` columns (all null: every photo stays
   private) and the review queue's index; `2026-12-17-sighting-zone-index.sql` adds the index behind a zone's network.
6. The app starts.

Scripts 2 and 3 change each table on its own. On an empty table, they drop `resource_name` and add `photo_id` as
`NOT NULL` at once, and `PhotoMigration` has nothing to do there. On a table with rows, they keep `resource_name` and
add `photo_id` as nullable. Each script is one transaction and refuses when it has already run, changing nothing.

`PhotoMigration` decides each photo's owner and visibility as follows:

- **Sighting photo:** owned by the sighting's observer, and private.
- **Zone photo:** owned by the zone's owner. It is public when the zone is shared with `EVERYONE`, and private otherwise.
- **Catalogue image:** no owner, and public.

Rows that name the same file share one photo, as the insects pipevine images do. A photo row that already names the
file with the same owner and visibility is reused.

`PhotoMigration` checks everything before it changes anything. It refuses the whole run, changing nothing, and names
each reason when:

- a file is missing;
- the `photos` space already holds a different file of the same name;
- one file is wanted by two owners, or with two visibilities;
- a `resource_name` is not a plain file name;
- the scripts have not run.

It copies each file, and its tile when it has one, from `<space>/<name>` to `photos/<name>` (and `photos/tiles/<name>`).
Each copy goes to a temporary file first and is then moved into place in one step, so a file is either whole or absent.
All its database writes and the schema change are one transaction:

- **Interrupted:** the database is left as it was. The files it had already copied stay, and a rerun finds them
  identical and reuses them.
- **Second run after success:** it finds nothing to move and changes nothing.

**It deletes no file.** The old files stay where they were, and the log names each one on a `left in place:` line. You
remove them yourself, after checking (step 8).

Run every command from the checkout of the new version. On the Docker stack, use the commands as written. On a
deployment, add the same `-f` files you start the stack with (`-f compose.yaml -f compose.production.yaml`) to every
`docker compose` command. The commands are otherwise the same. The local Docker database holds one zone photo and no
sighting photos, so there the move is that one photo plus the catalogue images.

1. Stop the app, start the database alone, and build the new `db-init` image, which holds `PhotoMigration`:

   ```bash
   docker compose stop app
   ```

   ```bash
   docker compose up -d db
   ```

   ```bash
   docker compose build db-init
   ```

2. Back up the database and the photo volume into `temp/`:

   ```bash
   docker compose exec -T db pg_dump -U naturalist -d naturalist > temp/before-photo-store.sql
   ```

   ```bash
   docker compose run --rm --no-deps --user root -v "$PWD/temp:/backup" --entrypoint tar db-init czf /backup/images-before-photo-store.tgz -C /data/images .
   ```

   Check that `temp/before-photo-store.sql` ends with `PostgreSQL database dump complete`, and that
   `tar tzf temp/images-before-photo-store.tgz | head` lists files.

3. Add the photos table:

   ```bash
   docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-16-photos.sql
   ```

   A successful run prints `NOTICE: added the photos table` and ends with `DO`.

4. Give the journal and zone photos a `photo_id`:

   ```bash
   docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-16-journal-zone-photo-ids.sql
   ```

   It prints one `NOTICE` per table and ends with `DO`. On the local Docker stack, the notices are
   `sighting_photo was empty: ...` and `zone_photo has rows: photo_id added, nullable, and resource_name kept ...`.

5. Give the organism images a `photo_id`:

   ```bash
   docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-16-organism-image-photo-ids.sql
   ```

   It prints one `NOTICE` per table and ends with `DO`. Check where the five tables now stand:

   ```bash
   docker compose exec -T db psql -U naturalist -d naturalist -c "SELECT table_name, column_name, is_nullable FROM information_schema.columns WHERE table_schema = 'public' AND table_name IN ('sighting_photo', 'zone_photo', 'insect_image', 'plant_image', 'arachnid_image') AND column_name IN ('resource_name', 'photo_id') ORDER BY 1, 2"
   ```

   - **Table with rows:** shows `photo_id YES` and `resource_name NO`.
   - **Table that was empty:** shows `photo_id NO` alone.

   An `ERROR` from step 3, 4 or 5 means that script changed nothing. Settle the reason it names, and run that step
   again.

6. Move the photos, keeping the output:

   ```bash
   docker compose run --rm --no-deps -T --entrypoint sh db-init -c 'exec java $JAVA_OPTS -cp /opt/naturalist/db-init.jar com.naturalist.seeder.PhotoMigration' > temp/photo-migration.log 2>&1
   ```

   Read `temp/photo-migration.log`. A successful run prints:

   - one `moved <space>/<name> -> photos/<name> (photo <id>, <owner> <visibility>, <n> references)` line per photo
     (`present` instead of `moved` for a file already in `photos/`);
   - a `left in place: <path>` line per old file;
   - a `Photo migration committed: ...` line, with the counts and the tables it finished.

   A run with nothing left to move prints `Nothing to move: ...` and changes nothing.

   **If it refuses:** it prints `Refusing to move the photos. Nothing was changed:` and lists every reason. Settle each
   one, then run this step again:

   - **A missing file:** restore it from the images backup.
   - **A different file of the same name already in `photos/`:** move that file aside.

   **If it fails midway** (a copy or database error): the database is unchanged, and some files may already be in
   `photos/`. Fix the cause and run the step again. It reuses those files, and first removes any partial copy
   (`photos/tiles/.migrating-*.partial`) the failed run left, with a `removed a partial copy ...` line.

   Check that every reference now resolves to a photo. This must print `0` for each table:

   ```bash
   docker compose exec -T db psql -U naturalist -d naturalist -c "SELECT 'sighting_photo', count(*) FROM sighting_photo t LEFT JOIN photo p ON p.id = t.photo_id WHERE p.id IS NULL UNION ALL SELECT 'zone_photo', count(*) FROM zone_photo t LEFT JOIN photo p ON p.id = t.photo_id WHERE p.id IS NULL UNION ALL SELECT 'insect_image', count(*) FROM insect_image t LEFT JOIN photo p ON p.id = t.photo_id WHERE p.id IS NULL UNION ALL SELECT 'plant_image', count(*) FROM plant_image t LEFT JOIN photo p ON p.id = t.photo_id WHERE p.id IS NULL UNION ALL SELECT 'arachnid_image', count(*) FROM arachnid_image t LEFT JOIN photo p ON p.id = t.photo_id WHERE p.id IS NULL"
   ```

   Then check the owners and visibility. On the local stack, the zone photo is the zone owner's, and `PUBLIC` when the
   zone is shared with everyone:

   ```bash
   docker compose exec -T db psql -U naturalist -d naturalist -c "SELECT coalesce(owner_name, '(catalogue)') AS owner, visibility, count(*) FROM photo GROUP BY 1, 2 ORDER BY 1, 2"
   ```

   Rerun the column check from step 5. Every table must now show `photo_id NO` alone.

7. Add the sighting photos' share columns and the zone network's index:

   ```bash
   docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-17-sighting-photo-share.sql
   docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-17-sighting-zone-index.sql
   ```

   The first prints `NOTICE: sighting_photo: the seven share columns and the share status index added, ...` and ends
   with `DO`; it refuses, changing nothing, when the columns are already there. The second prints
   `NOTICE: sighting_naturalist_zone_idx is in place` and ends with `DO`; it is safe to run twice.

8. Start the new version:

   ```bash
   docker compose up --build -d
   ```

   `docker compose logs db-init` must say `Database already initialized and matches the schema`, followed by a
   `Photos conformed (photos): ...` line. That line writes any tile an old photo lacked. If it reports drift, stop and
   investigate.

   Then check the photos are served:

   - a zone gallery and a sighting with photos show them, as their owner;
   - a species page shows its catalogue images, signed out;
   - each image links `/photos/<id>`.

   Only then remove the old files. The log names them. In a shell from `docker compose run --rm --no-deps -T
   --entrypoint sh db-init`, or in one command:

   ```bash
   grep '^left in place: ' temp/photo-migration.log | sed 's/^left in place: //' | docker compose run --rm --no-deps -T --entrypoint xargs db-init -d '\n' rm -f --
   ```

To undo after step 3 has run, stop the stack and put the database back as the dump holds it, as in "Giving zones an
owner" above:

```bash
docker compose stop app
docker compose exec -T db psql -U naturalist -d postgres -c 'DROP DATABASE naturalist' -c 'CREATE DATABASE naturalist'
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < temp/before-photo-store.sql
```

Then restore the photo volume from the backup:

```bash
docker compose run --rm --no-deps --user root -v "$PWD/temp:/backup" --entrypoint sh db-init -c 'find /data/images -mindepth 1 -delete && tar xzf /backup/images-before-photo-store.tgz -C /data/images'
```

Then start the previous version again. Until step 8, the move deleted no file, so restoring the volume only removes
the copies in `photos/`.

## Adding the reference sites (2026-12-23)

The version that cites a model's suggested page only from listed sites reads them from the new table
`reference_site`. On a database built before it, `db-init` reports the table as missing and the app does not start until
the script has run. It creates the table with EOL, iNaturalist and Wikipedia, and refuses, changing nothing, when the
table already exists:

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-23-reference-sites.sql
```

It ends with `DO`. Then start the new version:

```bash
docker compose up --build -d
```

The administrator edits the list at `/admin/reference-sites`.

## Adding zone stakeouts (one-off)

A database initialized before 2026-12-29 has no `stakeout_find.words` or `stakeout_find.looked_where`, and the first
start of a version that reads them refuses: `db-init` reports those columns as missing. Run the migration once, before
that start, from the checkout of the new version, with the same `-f` files you start the stack with. It is one
transaction: it lets a stakeout have no target organism and a find hold words instead of a visitor, and changes no
stored row. A second run changes nothing.

Once it has run, the previous version's `db-init` refuses the changed columns, so take a dump first. Stop the app:

```bash
docker compose stop app
```

```bash
docker compose up -d db
```

```bash
docker compose exec -T db pg_dump -U naturalist -d naturalist > temp/before-zone-stakeouts.sql
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-29-zone-stakeouts.sql
```

A successful run prints `NOTICE: stakeout and stakeout_find now hold zone stakeouts; no row was changed` and ends with
`DO`. Then start the new version:

```bash
docker compose up --build -d
```

To go back, restore the dump as in "Giving zones an owner" and start the previous version again. Whatever was recorded
after the dump is lost.

## Taking the private place names out of the catalogue text (one-off)

A database seeded before 2026-11-25 still shows, on public pages, two private place names that were then taken out of the
catalogue files. This migration gives each such text the words the files hold today, and renames the four seed lineages and
six chemistry property keys that were named after the places. The schema is unchanged, so `db-init` does not refuse and the
app can keep running. It is one transaction, and a second run changes nothing. A text somebody has edited is left alone and
named.

It does not touch naturalists' own records (sightings and observations), nor catalogue entries that a photo identification
wrote: the files have no text for those, so any place named there stays.

Run it before "Correcting the armour text and the mimics", which changes a sentence inside one of these texts.

```bash
docker compose up -d db
```

Take a dump first. It holds every table but EOL's, which are large and not touched here:

```bash
docker compose exec -T db pg_dump -U naturalist -d naturalist --clean --if-exists -t 'public.*' > temp/before-place-names.sql
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-30-catalogue-place-names.sql
```

A successful run prints a last `NOTICE` such as `359 cells updated, 0 left as edited, 0 already right, 0 with no row` and ends
with `DO`. An `ERROR` line means nothing was changed. The pages show the new text once the app restarts:

```bash
docker compose restart app
```

To go back, stop the app, restore the dump, which replaces those tables in one transaction, and start the app again. Whatever
was recorded after the dump is lost.

```bash
docker compose stop app
```

```bash
docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -1 -f - < temp/before-place-names.sql
```

```bash
docker compose start app
```
