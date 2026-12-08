# EOL Client — design, learnings & swap checklist

**Date:** 2026-08-23
**Status:** Intermediate placeholder shipped; real HTTP client deferred.

## Current state (shipped)

`external-authorities/eol/eol-client` is a new production module holding
`EolClient` — the app's `ExternalAuthority` bean. **For now it is a placeholder that
`extends EolClientMock`**, so the deployment runs on a production-named,
`@DomainService`-discovered bean temporarily backed by the in-memory fixture
authority. This deliberately mirrors the repository intermediate pattern:

| Repositories | EOL |
|---|---|
| `<domain>-repository-test` (holds the mock) | `eol-client-mock` (holds `EolClientMock`) |
| `<domain>-repository-rdms` → `<Entity>RepositoryRdms extends …Mock`, `@DomainService` | `eol-client` → `EolClient extends EolClientMock`, `@DomainService` |
| app depends on `-repository-rdms`; mock is test-support | app depends on `eol-client`; mock is test-support |
| bounded, temporary DAG inversion (rdms → repository-test) | bounded, temporary inversion (eol-client → eol-client-mock) |

Changes made:
- New module `external-authorities/eol/eol-client` (parent `eol`; depends only on
  `eol-client-mock`, which brings `eol-api` + `framework-test` + `framework` transitively).
- `EolClient` — `@DomainService`, `@ResilienceExempt` (no I/O yet), ctor `(NaturalistDatabase)`
  → `super(...)`.
- `EolClientMock` de-`final`ed so the intermediate can extend it (the repository mocks are
  likewise non-final).
- `apps/management-console` now depends on `eol-client` (was `eol-client-mock`); `EolClient`
  is discovered by `DomainServiceScan` as the sole `ExternalAuthority` bean, so the manual
  `IdentificationConfiguration` `@Bean` was deleted (the config held nothing else).
- Root `dependencyManagement` + `external-authorities/eol/pom.xml` `<modules>` updated.

Net effect: identical runtime behaviour to before (fixture-backed EOL lookups, no network),
but the production seam now exists — the real client is a body swap, not a rewire. Every
`@SpringBootTest` stays network-free.

## Decisions locked for the real client (do not re-litigate)

- **HTTP client: OkHttp** (`com.squareup.okhttp3:okhttp`). Already recognised by
  `ResilienceComplianceTest.HTTP_CLIENT_PREFIXES` (`okhttp3`), so the resilience gate applies
  and is satisfied by taking `Resilience` + wrapping calls.
- **Selection = classpath (rdms pattern).** The real client ships on the app classpath as the
  bean; the mock is test-support constructed directly by tests. No property/profile gate.
- **Port scope only:** implement the three `ExternalAuthority` methods — `source()`,
  `lookup(EntityName) → Set<AuthorityReference>`, `fetchContent(AuthorityReference) →
  AuthorityContent`. Enriching `Eol.citation(...)` metadata from the pages API is out of scope
  (the port does not ask for it).
- **Offline test suite:** OkHttp `MockWebServer` + captured JSON fixtures. No test performs
  real network I/O; live calls happen only in dev-time verification and manual smoke.

## What the real client needs (deferred work)

### Contract to satisfy (`kernels/authority`)
- `AuthoritySource source()` → `Eol.SOURCE` (`"eol"` / `"Encyclopedia of Life"`).
- `Set<AuthorityReference> lookup(EntityName subject)` — empty set = "nothing known" (never
  null); validate `subject` via `Observer`.
- `AuthorityContent fetchContent(AuthorityReference ref)` — `content` must be **non-blank**
  (record invariant); decide the no-text fallback (throw vs minimal title summary) and test it.
- `eol-api` already provides `Eol.SOURCE`, `Eol.deepLink(EolPageId)` →
  `https://eol.org/pages/{id}`, and `EolPageId`. Build refs as
  `new AuthorityReference(Eol.SOURCE, Eol.deepLink(pageId))`.

### EOL API — verified 2026-12-07 (live calls), checked against the docs 2026-12-08
The docs page (`https://eol.org/docs/what-is-eol/classic-apis`) sits behind a Cloudflare bot
check that blocks scripted readers; Pat cleared it in Chrome on 2026-12-08 so it could be
read. The `/api/` paths answered without a challenge. Fixtures:
`eol-client/src/test/resources/eol/` (its `README.md` lists each request).

**The docs and the live API disagree; build against the live behaviour.** The docs call these
"Classic APIs" from EOL v2, to be "rebuilt with back compatibility in due course". On
2026-12-08, with `Apis mellifera` and `Apis` as test cases, none of the documented filters had
any effect:

| Documented | What the docs say | Live |
|---|---|---|
| search `exact` (prose only, not in the parameter table) | return only whole-name matches | ignored (`true` and `1` alike) |
| search `page` | 30 results a page | 50 a page (`itemsPerPage: 50`) |
| search `key=` (in the sample URL) | not described | not needed |
| pages `details` | default `false`: identifiers, type and subject only | descriptions arrive with or without it |
| pages `language` | default `en`; "provides the results in the specified language" | ignored, also with `zh-Hans` |
| pages `licenses` | pipe-delimited filter, e.g. `cc-by\|pd` | ignored: CC BY-SA and BY-NC-SA texts still come back |
| pages `subjects` | pipe-delimited filter | ignored (`overview`, `brief_summary`) |
| pages `vetted` | `0`–`4`, values undefined | ignored (`1`) |
| pages ordering | trusted first, then by rating; "the overview text has highest priority" | consistent (all texts `Trusted`), but the language mix means the first text is often not English |

So the client filters by language, licence and subject itself. If EOL ever starts honouring
these filters, the client-side filtering stays correct; it just has less to remove.

- **No token.** Both endpoints answer `200` anonymously. Nothing to add to `SecretProvider`.
- **Search:** `GET https://eol.org/api/search/1.0.json?q=<name>` →
  `{totalResults, startIndex, itemsPerPage: 50, results: [{id, title, link, content}]}`.
  Page id = `results[].id` (numeric). No match = `200` with `totalResults: 0, results: []`.
  - The match is **fuzzy, and `exact=true` changes nothing**: `q=Apis` puts *Avicennia
    officinalis* first and the genus (`104135`) fourth. The client must keep only results whose
    `title` equals the subject's name (case-insensitive).
  - **Several pages can share a title** (`Apidae` → 677, 66506830, 66506994, …; `Hymenoptera`
    → 648, 67810251, …). The lowest-numbered page was the established one in both cases, but
    that is an observation, not a documented rule. `lookup` returns a `Set`, so returning one
    reference per same-titled page is also legal. Decide this.
  - `EntityName` is kebab-case (`apis-mellifera`); the query needs the scientific name
    (`Apis mellifera`). Converting needs only the first letter capitalised for a species, but the
    client receives a bare `EntityName` without its rank.
- **Pages:** `GET https://eol.org/api/pages/1.0/<id>.json?details=true&texts_per_page=75&images_per_page=0&videos_per_page=0&sounds_per_page=0&maps_per_page=0&taxonomy=false`
  → `{taxonConcept: {identifier, scientificName, richness_score, dataObjects: [...]}}`.
  Text = `dataObjects[].description` (HTML, so strip the tags), with `language`, `subject`
  (e.g. `["Brief Summary"]`, `["Comprehensive Description"]`, `["Habitat"]`), `vettedStatus`,
  `title`, `license`, `rightsHolder`, `source`.
  - **`language=en` is ignored**, and so are `subjects=` and `vetted=`: the first objects
    returned for *Apis mellifera* are Chinese. The client must ask for many texts and keep
    `language == "en"`, preferring `Brief Summary`.
  - **`details=false` is ignored** too: descriptions always arrive. Responses are large
    (0.7–2 MB at 75 texts for one page), so allow a generous read timeout and size budget.
  - `texts_per_page` is capped at 75; `texts_page=2,3,…` pages further (the genus *Apis* has 110
    texts, and the third page is empty).
  - **English coverage at parent ranks is patchy:** species *Apis mellifera* has 8 English
    texts, family *Apidae* 4, order *Hymenoptera* 1, and genus *Apis* **none** in all 110.
    So even the real client leaves some new parent ranks without content (PL-13's option c
    caveat, now measured): `fetchContent`'s no-English-text branch is a normal path, not an
    edge case.
- **Unknown page id → HTTP 500** with an HTML body, not a 404. Treat a non-`200` as "nothing
  known" only after the search said the page exists; otherwise it is a failure to notice.
- **Each text carries its own `license`** (CC BY-SA, CC BY-NC, …) and attribution
  (`rightsHolder`, `source`). Text that is passed to the model and stored in a description is
  derived content. Decide what attribution the stored description needs, and which licences
  to accept: the `licenses` filter is ignored, so excluding NC or SA texts happens client-side.
  Of the 75 *Apis mellifera* texts, 65 are CC BY-SA, 7 BY-NC-SA, 2 BY-NC and 1 CC BY.
- **Host:** `eol.org` (Cloudflare-fronted). Add it to the ADR-029 egress allowlist when the
  real client lands. Cloudflare already challenges the site's HTML pages, so if it ever does the
  same to `/api/`, the client sees HTML instead of JSON. Parse failures must be noticed, not
  swallowed.

### Implementation shape
- `EolClientConfig` record (`baseUrl`, search/pages paths, timeout, `searchLimit`) with
  `defaults()`; keep `baseUrl` injectable so `MockWebServer` tests point at `localhost`.
- `EolClient(EolClientConfig, Resilience)` builds an `OkHttpClient`; `lookup`/`fetchContent`
  execute the GET **through the `Resilience` facade** (bulkhead + timeout + retry, mirroring
  `AnthropicVisionService`), then delegate to package-private static parse methods.
- Package-private Jackson DTOs (`EolSearchResponse`, `EolPageResponse`) with
  `@JsonIgnoreProperties(ignoreUnknown = true)`, matching the verified field paths.

### Resilience + ArchUnit (enforced the moment OkHttp is on the classpath)
`ResilienceComplianceTest` (runs in management-console over `com.naturalist` main classes)
will require any class depending on an `okhttp3` type to be `@Resilient` AND to reach the
`Resilience` facade. So the real `EolClient` must:
- carry `@Resilient(name = "authority.eol")` (replacing `@ResilienceExempt`),
- take `Resilience` and actually call it, and
- have `authority.eol` registered as a `ResilienceConfig` in
  `apps/.../resilience/ResilienceConfiguration` (and in `ResilienceNameValidator` if it
  enumerates names).

### Testing
- `MockWebServer` enqueues the captured fixtures; assert `lookup` → deep-link ref, empty
  results → empty set, null subject → `InvariantViolationException`; `fetchContent` → non-blank
  `AuthorityContent`. Parse methods also unit-tested directly against fixtures.

## Swap checklist (turning the placeholder into the real client)
1. Add `okhttp3` (+ `mockwebserver` test) to `eol-client/pom.xml` and pin the OkHttp version in
   root `dependencyManagement`.
2. ~~Verify the EOL API + capture fixtures~~ — done 2026-12-07 (above).
3. Replace `EolClient extends EolClientMock` with the OkHttp body + `EolClientConfig` +
   DTOs + parse methods; ctor `(EolClientConfig, Resilience)`.
4. Swap `@ResilienceExempt` → `@Resilient(name="authority.eol")`; register the config.
5. Drop the `eol-client-mock` dependency from `eol-client/pom.xml` (inversion severed).
6. Re-`final` `EolClientMock` if nothing else extends it (optional tidy).
7. `mvn verify` — `ResilienceComplianceTest`, `InsectsControllerWebMvcTest` (context boots on
   the real bean), and the new `MockWebServer` tests all green; suite stays offline.
