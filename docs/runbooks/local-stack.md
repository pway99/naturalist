# Run the full stack in Docker

This runs the packaged app with its own Postgres and image storage, shaped like production. It needs
only Docker, not Java or Maven. It doesn't touch the standing test database on port 5432.

## Start it

```bash
deploy/create-secrets.sh
```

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
| `compose.override.yaml` | Local only, loaded automatically: published ports, a mail catcher, and the challenge in log-only mode |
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

It loads chemistry, library, plants, insects and the usage budgets. The plants and insects load
includes the seed field observations, because catalog photos hang off them. It loads no accounts,
naturalists, garden or soil records, so those tables start empty.

It doesn't apply later schema changes, because the project has no migration tool yet. A changed
schema needs a manual change to an existing database. Until that change is made, `db-init` refuses and
the app doesn't start, so the drift shows up as one error at startup instead of a SQL failure on every
page that reads the changed table. To compare, `db-init` builds the declared schema in a scratch
`naturalist_expected` schema inside a transaction that it always rolls back.

If initialization fails partway, the database has tables but no record, so later starts refuse. On a
database with nothing worth keeping, start again with the reset below.

## Metrics and alerts

Prometheus reads `/actuator/prometheus` from the app's management port, 8081, over the private
Compose network. Only `health` and `prometheus` are exposed there. The public port refuses every
actuator path, and the host can't reach 8081 because nothing publishes it.

Violations are on `naturalist_invariant_check_total`. Try this in the Prometheus UI:

```promql
sum by (name) (naturalist_invariant_check_total{outcome="violated"})
```

Locally, alerts arrive in Mailpit. `ChallengeOff` always fires after about 5 minutes, because the
local stack runs the challenge in log-only mode, so that email shows the whole path works. To see a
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
- Vision identification is off. To try it, set `NATURALIST_VISION_PROVIDER` and add the
  `model-credential` secret as `compose.production.yaml` does.

## Never publish the app's port in production

Tomcat trusts forwarded client addresses from private-range peers, and a published port reaches the
app from the Docker gateway, which is a private address. On a public host, a caller could then forge
their address and dodge the rate limits. That's why `compose.yaml` publishes nothing and the
override binds to `127.0.0.1` only.

Never point the tunnel at port 8081 either: it serves metrics to anyone who can reach it.
