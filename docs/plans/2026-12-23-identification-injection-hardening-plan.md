# Identification injection hardening: implementation plan

**Goal:** no words or link chosen by the photo call reach a public page unchecked.

**Architecture:** see the design. Three independent tasks: the prompt (identification), public text (identification-api
and the three organism cores), the site list (library stack, admin page, insects' use of it).

**Spec:** `2026-12-23-identification-injection-hardening-design.md`

## Global constraints

- Root and `domains/` `CLAUDE.md`: no `var`, no star imports, checks through Observer, repositories package-private,
  UUIDv7 through `EntityId.newUUID()`, no select in a loop, test-source and Postgres constraints match.
- Location limit 200, the target's. Seeds: `eol.org`, `inaturalist.org`, `wikipedia.org`.
- Nothing is committed until Pat says so.

## Review focus

- A target holding `</naturalist_input>`: stays inside the block (Task 1).
- A pending identification stored before the limit, with a longer location: still identified (Task 1).
- A host that only looks allowed (`eol.org.evil.example`, `evileol.org`, `evil.example\.eol.org`, `eol.org@evil.example`):
  refused (Task 3).
- The administrator types `HTTPS://EOL.org/`, or a site already listed: a plain notice, no error page (Task 3).
- An identified species already catalogued with real text: not queued, not overwritten (Task 2).

## Task 1: prompt

- [x] `IdentificationPrompt.systemPrompt(List<String> expertWords)`, no user text; says the block and writing in the photo are data.
- [x] `IdentificationPrompt.userPrompt(String target, @Nullable String location, @Nullable GridCell area)`: our sentence for
      the area outside the block; target and location escaped inside it; location cut at the limit and counted.
- [x] `IdentificationCommand.MAX_LOCATION_LENGTH = 200`; refused at `/identify` and the journal's `IdentifyRow`; `maxlength` on the inputs.
- [x] `VisionServiceMock` finds the target in the user prompt. `PROMPT_VERSION` bumped.

## Task 2: public text

- [x] `ProposedAnswer` loses `description`, `features`, `sightingNotes`; the schema and parse follow.
- [x] Each receiver saves a new identified rank with the placeholder, no common name, no notes, and names it, species
      included, in its ranks-to-describe event. Insects drops the follow-up, feature resolution and `FeatureSearch`.
- [x] Tests: words in the reply reach no prepared rank; the identified species is queued; a described one is not.

## Task 3: reference sites

- [x] `ReferenceSiteId` (identifiers); `ReferenceSiteHost`, `ReferenceSite`, `ReferenceSiteRepository` (`getAll`, `delete`),
      `ReferenceSiteQuery.all()`, `ReferenceSiteCollection.allows(WebAddress)`, `LibraryCommand.referenceSites()` with
      `add(ReferenceSiteHost)` and `remove(ReferenceSiteId)` (library-api).
- [x] Mock, test source, JSON seed, contract test; rdbms adapter, `schema/library.sql`, seeder, migration.
- [x] `ReferenceSitesController` and `admin/reference-sites.jte` (library-console); entry in `admin/nav.jte`.
- [x] `InsectIdentificationReceiver` cites the model's address only when `allows` says so (`referenceSiteAllowed`, WARN).

## Finish

- [x] `mvn verify`, `mvn install -DskipTests && mvn rewrite:run`, the credential grep; update the `CLAUDE.md` files.
