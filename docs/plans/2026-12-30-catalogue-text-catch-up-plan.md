# The database catches up: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** No public page of a database seeded before 2026-11-25 names the property, and its catalogued species have their EOL pages.

**Architecture:** One hand-run migration sets the affected catalogue cells to what the catalogue files say today. The EOL pages need no
code: the admin action that fills them exists.

**Tech stack:** PostgreSQL 16, a `*MigrationIT` in `apps/test-db-seeder`.

**Spec:** [2026-12-30-naturalist-app-explore-design.md](2026-12-30-naturalist-app-explore-design.md), "Beside step 1". The clean-up it completes
is commit `a9e23943f`.

## Global constraints

- **The migration, its test and every message leave out the old name.** A cell is recognised by the `md5` of its text.
- Only public catalogue text changes. A naturalist's own records (`sighting`, `insect_observation`, `arachnid_observation`) are not touched.
- A cell whose text is neither the old nor the new is somebody's edit: it is reported by table, key and column, and left alone.
- One `DO` block, safe to run twice, with a dump taken first, as the other files in `deploy/migrations/` do.
- **Nothing is run against Pat's database, and nothing is committed, without his word.**

## What is affected

Read from the running database on 2026-12-30, rows whose text has a name the clean-up removed: `insect_order` 7, `insect_family` 17,
`insect_genus` 12, `insect_species` 15, `insect_life_stage` 38, `plant_order` 14, `plant_family` 15, `plant_genus` 20, `plant_species` 17,
`plant_program` 3, `cultivar` 8, `seed_lineage` 6, `product_property` 7, `clade` 2, `arachnid_species` 1.

## Review focus

- A cell edited since the seed is reported, not overwritten.
- A row the files no longer have is reported, not deleted.
- A second run changes nothing and says so.

### Task 1: The migration

**Files:** Create `deploy/migrations/2026-12-30-catalogue-place-names.sql`, `apps/test-db-seeder/src/test/java/com/naturalist/seeder/CataloguePlaceNamesMigrationIT.java`.
Modify `docs/runbooks/local-stack.md` (a one-off section like "Adding zone stakeouts", with the dump first).

- [ ] **Step 1: Find the cells.** Seed a scratch database from the files with `apps/test-db-seeder`. For each table above, join it to a read-only
  copy of the running one on its natural key, and list each text column that holds a removed name in the running copy: table, key, column,
  `md5` of the old text, the new text. Working files stay in the scratchpad.
- [ ] **Step 2: Write the failing test**, extending the pattern of `CatalogSearchNamesMigrationIT`: a cell holding the old text becomes the file's
  text; a cell with other text is unchanged and named in a `NOTICE`; an unlisted column is unchanged; a second run changes 0 cells; a missing table
  refuses with nothing changed. The old text in the test is made up, and its `md5` is passed as the migration's own rows are.
- [ ] **Step 3: Write the migration** as a list of `(table, key, column, old_md5, new_text)` rows applied in one loop, ending with
  `NOTICE: <n> cells updated, <m> left as edited`. The new text comes from the seeded database, never typed.
- [ ] **Step 4:** The test passes on the scratch database, and so does the credential grep. Searching both new files for the names finds nothing.
- [ ] **Step 5:** Run it on a restored copy of the running database: every table above then counts 0. Report any cell left as edited to Pat.

### Task 2: Pat's database, on his word

- [ ] **Step 1:** Dump, then run the migration, by the runbook.
- [ ] **Step 2:** Pat signs in as admin and uses the EOL pages action on `/admin/catalog`.
- [ ] **Step 3:** `/api/v1/insects/species/battus-philenor` has no removed name, and `insect_species` and `plant_species` have `eol_page_id` set. Any
  still empty are listed for step 4 of the design.
