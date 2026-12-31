-- One-off: add the index behind who is recorded with an organism (2026-12-30). A clue asks which records name a page as
-- their value (who eats it, who visits it); trait_object_page on (object_page_id, predicate_id), over the records that
-- name one, serves that read. It is created exactly as
-- external-authorities/eol/eol-repository-rdbms/src/main/resources/schema/eol-traits.sql defines it. It changes no data.
--
-- Idempotent: CREATE INDEX IF NOT EXISTS, so it is safe to run twice. It touches no other object. It is not applied
-- automatically; run it by hand against the hosted database before starting the build that shows the clues. A TraitBank
-- release loaded by that build's importer has the index already; one an older importer loaded has not.

DO $index$
BEGIN
    IF to_regclass('eol_traits.trait') IS NULL THEN
        RAISE EXCEPTION 'Refusing to add the trait object index: eol_traits.trait does not exist. Nothing was changed.';
    END IF;

    CREATE INDEX IF NOT EXISTS trait_object_page ON eol_traits.trait (object_page_id, predicate_id)
        WHERE object_page_id IS NOT NULL;

    RAISE NOTICE 'trait_object_page is in place';
END
$index$;
