-- One-off: each catalogued rank holds the EOL page it sits on (2026-12-17).
--
-- The twelve rank tables of insects, plants and arachnids (order, family, genus, species) gain a nullable
-- eol_page_id VARCHAR(18), the last column, and a unique index on it (NULLs repeat), exactly as insects.sql, plants.sql
-- and arachnids.sql define them, so db-init's drift check passes afterwards. It changes no data: every rank starts with
-- no page. POST /admin/eol/pages/backfill (an admin, on /admin/catalog) then places each rank on EOL's tree and fills it.
--
-- It refuses (RAISE EXCEPTION, nothing changed) when any of the twelve tables is missing. It is idempotent (ADD COLUMN
-- IF NOT EXISTS, CREATE UNIQUE INDEX IF NOT EXISTS), so it is safe to run twice. It is one DO block, so it either changes
-- all twelve tables or none. It touches no other table. It is not applied automatically; run it by hand against the
-- database before deploying the build that reads eol_page_id.

DO $rank_eol_pages$
DECLARE
    tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY['insect_order', 'insect_family', 'insect_genus', 'insect_species',
                               'plant_order', 'plant_family', 'plant_genus', 'plant_species',
                               'arachnid_order', 'arachnid_family', 'arachnid_genus', 'arachnid_species'] LOOP
        IF to_regclass(tbl) IS NULL THEN
            RAISE EXCEPTION 'Refusing to add rank EOL pages: % does not exist. Nothing was changed.', tbl;
        END IF;
    END LOOP;

    FOREACH tbl IN ARRAY ARRAY['insect_order', 'insect_family', 'insect_genus', 'insect_species',
                               'plant_order', 'plant_family', 'plant_genus', 'plant_species',
                               'arachnid_order', 'arachnid_family', 'arachnid_genus', 'arachnid_species'] LOOP
        EXECUTE format('ALTER TABLE %I ADD COLUMN IF NOT EXISTS eol_page_id VARCHAR(18)', tbl);
        EXECUTE format('CREATE UNIQUE INDEX IF NOT EXISTS %I ON %I (eol_page_id)', tbl || '_eol_page_id_uq', tbl);
    END LOOP;

    RAISE NOTICE 'eol_page_id and its unique index are in place on the twelve rank tables';
END
$rank_eol_pages$;
