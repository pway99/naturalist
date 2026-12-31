# Hosting readiness

What must happen before the app takes public traffic at `backyardnaturalist.app`. This is a summary:
each item links to the document that owns the detail. The
[work plan](plans/2026-11-05-public-launch-work-plan.md) owns the order. Status as of 2026-11-05.

The packaged jar runs in Docker with its own database, and the abuse protection and spend ceilings
are built. What remains is the code gaps below and the setup that only happens outside this repo.

## 1. Decide

| Decision | Options and context |
|---|---|
| Host | Undecided. The [secrets plan](plans/2026-11-02-secrets-and-endpoint-protection-plan.md) suggests Fly.io, then Cloud Run. It must offer Postgres, a persistent disk or an image-store alternative, and secret injection. |
| Email provider | Undecided. It needs a sending domain with SPF and DKIM. DigitalOcean blocks outbound SMTP ports 25, 465 and 587 on new Droplets, so either pick a provider that accepts port 2525 or ask DigitalOcean to unblock 587. The egress proxy follows `SPRING_MAIL_PORT` either way (ADR-029). |
| Model spend limit | The secrets plan proposes $60 a month for the production workspace. |
| Who gets identification | `naturalist.access.grant-policy` is `self-serve`, so every registrant gets `VISION`, within the usage budgets. Confirm this is right for launch. |
| Outside heartbeat check | Undecided. It receives the `Watchdog` alert every few minutes and must alert you when it stops, because nothing on the host can report the host dying. |

## 2. Close the code gaps

- [x] **Create a production database.** The `db-init` service creates the schema without dropping
  anything and loads the public catalog with no accounts. It refuses a database it didn't initialize
  ([local stack runbook](runbooks/local-stack.md)).
- [ ] **Apply later schema changes: blocks the first schema change after launch.** The project has
  no migration tool.
- [ ] **Review the seed field observations before going public.** The catalog load includes them,
  because catalog photos hang off them. They name real observers and places, such as a town, and they
  appear on public pages.
- [x] **Strip photo metadata: blocks public hosting.** Done 2026-11-09: every upload is stripped of
  EXIF, XMP, IPTC and comments (orientation kept) in the insects commands and again in
  `FilesystemImageStore.store`, and the seed photos were rewritten. Only a coarse 2.5' grid cell is
  kept as the observation's area (PL-17,
  [design](plans/2026-11-08-photo-location-privacy-design.md)).
- [ ] **Account recovery.** There is no password reset, and `/reset/**` has no controller behind it.
  Someone who registers another person's email can lock them out of that address
  ([S1](notes/2026-11-03-security-review.md)). Reset would fix this, including ending sessions on
  reset and suspend. The cheaper option is new wording on the confirm page plus purging accounts
  never verified after 24 hours, but forgotten passwords would remain unrecoverable.
- [ ] **Licence and attribution for every EOL trait fact.** The TraitBank dump carries no licence;
  each of its ~750 source datasets keeps its own. EOL publishes each source as a Zenodo record
  linked to `eol.org/resources/<id>`, which gives its name and, for about half, a licence (CC0 or
  CC-BY 4.0); the rest say "not specified" there and need their licence from the source's own
  archive or by hand. The June 2026 dump itself is CC-BY-4.0 as EOL's compilation, credited once per page; that does
  not settle any source's own licence. Every fact the app shows names its source, links to it, and states its licence
  where we know it ([traits design](plans/2026-12-09-eol-traits-design.md)). A source whose licence we cannot find may
  be shown with that credit (Pat, 2026-12-31). Before going public, an About page says where our data comes from and how
  to ask for a correction or removal, and any source whose terms forbid our use is removed. If the app ever charges,
  look again at the non-commercial sources first.
- [ ] **Room for the EOL data in hosted Postgres.** The whole TraitBank is hosted (Pat, 2026-12-09:
  "host the trait data on the server"), beside the EOL hierarchy, from the June 2026 Neo4j dump.
  Estimated 11–14 GB for traits (repeated texts stored once) and ~5 GB for the hierarchy; a traits load
  needs room for two releases, about 28 GB at peak beside the live hierarchy, plus WAL, on the 80 GB
  Droplet disk beside photos, logs and Prometheus. Measure the real size after the local import; if peak
  plus other use passes 60% of the disk (likely), attach a DigitalOcean block volume for
  `/data/database` and point the storage alerts at it. Export the dump to CSV on the laptop, run the
  importers on the VM from the copied CSV set, not through a tunnel, and `drop-previous` after each
  promote. Trimming (kinds of fact nobody browses, such as type-specimen repositories) stays an option
  if the size disappoints ([traits design](plans/2026-12-09-eol-traits-design.md), "On the hosted VM").
- [x] **Measure image reads under load.** Done 2026-11-10: buffering whole photos took the app down at
  100 concurrent 20 MB reads, so reads now stream from disk; 200 concurrent are all served with the
  heap under 160 MB (PL-16).
- [x] **Get CI running.** Done 2026-11-08: the repository's Actions were behind the Actions tab's
  "enable workflows" gate, which drops push events silently while the API still reports Actions
  enabled. The first run (`b50a2e3f`) passed in 4m22s, `PackagedJarIT` and the alert rule tests
  included. `ci` now also runs by hand (`gh workflow run ci`).

## 3. Set up outside the repo

The first two need no host and can start now.

- [ ] **Model vendor** ([secrets plan](plans/2026-11-02-secrets-and-endpoint-protection-plan.md),
  step 0): separate production and development workspaces, a spend limit on each, a scoped
  `model-credential` for each, and retire the current one. Record each in the
  [rotation log](runbooks/secret-rotation.md).
- [ ] **Cloudflare** ([edge runbook](runbooks/cloudflare-edge.md), steps 1, 3 and 4): zone and TLS,
  the challenge widget, and the security rules.
- [ ] **Host:** Postgres with backups, persistent storage for `naturalist.images.root`, and secret
  injection. Install Docker from Docker's own `docker-ce` packages, **Engine 26 or later**, not
  Ubuntu's `docker.io`: older engines still resolve outside names on the app's internal network
  (ADR-029).
- [ ] **EOL hierarchy:** size the Postgres disk for it. DH 3.2 is 1.9 GB of tables and indexes, and
  an import holds two copies (live plus `_next`, or live plus `_previous` until `drop-previous`), so
  plan on 4 GB, plus about 2 GB of write-ahead log while it loads. The nightly `pg_dump` (launch 3.5)
  leaves it out with `--exclude-schema 'eol_hierarchy*'`: the importer rebuilds it from the Zenodo
  archive. Before the first start, run the EOL migration
  ([local-stack runbook](runbooks/local-stack.md), "Adding the EOL hierarchy"), then load and promote
  with `apps/eol-importer`.
- [ ] **EOL traits:** size the Postgres disk for them (estimated 11–14 GB live and up to twice that
  during a load; measure after the local import, design `2026-12-09-eol-traits-design.md`). The nightly
  `pg_dump` leaves them out with `--exclude-schema 'eol_traits*'`, as it does `eol_hierarchy*`: the
  importer rebuilds them. Before the first start, run the EOL traits migration
  ([local-stack runbook](runbooks/local-stack.md), "Adding the EOL traits"), then load and promote
  with `apps/eol-importer`.
- [ ] **Tunnel** (edge runbook, step 2), with no inbound ports on the origin.
- [ ] **Email:** the sending domain, and a real `naturalist.email.from`.
- [ ] **Heartbeat:** create the outside check, and put its private address in `secrets/heartbeat-url`.

## 4. Configure the deployment

Pass these at deploy time, with secrets from the host's secret store. Never set either `log-only`
flag: they print emailed tokens and turn the challenge off.

| Setting | Value |
|---|---|
| `spring.datasource.*` | The production database. The main `application.yml` still points at the local test database. |
| `spring.mail.*` | The email provider |
| `naturalist.email.public-url` | `https://backyardnaturalist.app` |
| `naturalist.admin.username`, `naturalist.admin.password` | A real admin account, not a README example |
| `naturalist.vision.provider` | `anthropic`, plus the `model-credential` secret |
| `naturalist.secrets.source` | `environment` or `file`, depending on the host |
| `naturalist.challenge.site-key`, `naturalist.challenge.expected-hostname` | From the widget, and `backyardnaturalist.app`, plus the `challenge-credential` secret |
| `naturalist.images.root` | The persistent storage path |
| `secrets/alert-email` | Where the app's usage alerts and Alertmanager's alerts go: an address at `backyardnaturalist.app`. A file, not a setting, so it stays out of the image and `.env`. `compose.production.yaml` requires it |

## 5. Prove it before going public

Run these against the deployment while the address is still unannounced.

- [ ] **A real login and sign-up through the real widget.** Test keys can't prove this because they
  return no action. It can be rehearsed before a host exists by running the jar behind a tunnel
  from a laptop, with throwaway data.
- [ ] **The [edge runbook's](runbooks/cloudflare-edge.md) post-deploy checks,** including that the
  origin refuses direct connections.
- [ ] **The session cookie is `Secure`** when served through the tunnel (S2). It depends on the
  forwarded scheme and hasn't been observed yet.
- [ ] **Forged client addresses are ignored** (secrets plan, step 8). As written, that check posts
  to `/login` from a script, which rule E2 now challenges first, so it needs rewriting to carry a
  browser's clearance.
- [ ] **One real identification,** with `/admin/resilience` listing `vision.identification` and
  `vision.identification.client`.
- [ ] **Real email:** a verification message arrives and its link works.
- [ ] **Credential rotation rehearsal** ([runbook](runbooks/secret-rotation.md)), then rotate after it.
- [ ] **Restore a database backup** at least once.
- [ ] **Alerts arrive by real email.** The rules are written and tested (below), but delivery has only
  been seen in Mailpit.
- [ ] **The heartbeat check alerts** when Alertmanager is stopped.
- [ ] **The app reaches only its allowed hosts:** `deploy/egress-proxy/check.sh -f compose.yaml -f
  compose.production.yaml` prints `egress allowlist holds`, including the mail host (ADR-029). Then
  the identification, real email and real login checks above prove the proxy carries the real calls.
- [ ] **The tunnel can't reach metrics:** `https://backyardnaturalist.app/actuator/prometheus` is refused.

## Already done

- Packaged jar renders pages, guarded by `PackagedJarIT`.
- Edge design, and the [runbook](runbooks/cloudflare-edge.md) to stand it up (ADR-027).
- Bot challenge on login and registration, failing closed, with per-client and global rate limits.
- Secrets through `SecretProvider`, and layered spend ceilings for identification (ADR-028).
- The app can reach only the model vendor, the challenge endpoint and the mail host, through an
  allowlist proxy, with no other route or DNS out (ADR-029).
- Client address trusted only from the local connector.
- Metrics on a private port, read by Prometheus, with alerts through Alertmanager
  ([local stack runbook](runbooks/local-stack.md)).
- Storage alerts: free space on the image store and database volumes (warn under 20% free or when
  the trend fills the disk within three days, page under 5%), and a failed photo delete (launch 1.8).
- A [security review](notes/2026-11-03-security-review.md) with no findings at its reporting bar, apart from the items above.
