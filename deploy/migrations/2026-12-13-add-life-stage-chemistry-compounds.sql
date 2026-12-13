-- One-off: add the compounds a life stage's chemistry role names to a database db-init built before them
-- (2026-12-13, relationship graph). Runbook: docs/runbooks/local-stack.md, "Adding the life-stage compounds (one-off)".
--
-- It creates the table insect_life_stage_chemistry_compound exactly as
-- domains/insects/insects-repository-rdbms/src/main/resources/schema/insects.sql defines it (without its DROP), so
-- db-init's drift check passes afterwards, and inserts the compounds the four pipevine swallowtail stages name, as
-- domains/insects/insects-repository-test/src/main/resources/insects/life-stages.json holds them: aristolochic-acid-i
-- (ordinal 0) and aristolochic-acid-ii (ordinal 1) for each of battus-philenor-egg, -larva, -pupa and -adult. Each row
-- finds its life_stage_id by the stage's name; a stage the database does not hold gets no rows.
--
-- It refuses (RAISE EXCEPTION, nothing changed) when the table already exists. It is one DO block, so it is one
-- statement and one transaction: it either adds everything or changes nothing, with or without psql's
-- --single-transaction. It touches no other table. It is not applied automatically; run it by hand against the hosted
-- database before deploying the build that draws the relationship graph. Tested by AddLifeStageCompoundsMigrationIT.

DO $compounds$
DECLARE
    added INTEGER;
BEGIN
    IF to_regclass('insect_life_stage_chemistry_compound') IS NOT NULL THEN
        RAISE EXCEPTION 'Refusing to add the life-stage compounds: insect_life_stage_chemistry_compound already exists. Nothing was changed.';
    END IF;

    CREATE TABLE insect_life_stage_chemistry_compound (
        life_stage_id BIGINT      NOT NULL REFERENCES insect_life_stage(id),
        ordinal       INTEGER     NOT NULL,
        compound_name VARCHAR(96) NOT NULL,                 -- cross-domain chemistry slug, no FK
        PRIMARY KEY (life_stage_id, ordinal)
    );

    INSERT INTO insect_life_stage_chemistry_compound (life_stage_id, ordinal, compound_name)
    SELECT ls.id, named.ordinal, named.compound_name
    FROM (VALUES
              ('battus-philenor-egg', 0, 'aristolochic-acid-i'),
              ('battus-philenor-egg', 1, 'aristolochic-acid-ii'),
              ('battus-philenor-larva', 0, 'aristolochic-acid-i'),
              ('battus-philenor-larva', 1, 'aristolochic-acid-ii'),
              ('battus-philenor-pupa', 0, 'aristolochic-acid-i'),
              ('battus-philenor-pupa', 1, 'aristolochic-acid-ii'),
              ('battus-philenor-adult', 0, 'aristolochic-acid-i'),
              ('battus-philenor-adult', 1, 'aristolochic-acid-ii')
         ) AS named (stage_name, ordinal, compound_name)
    JOIN insect_life_stage ls ON ls.name = named.stage_name;
    GET DIAGNOSTICS added = ROW_COUNT;

    RAISE NOTICE 'added % life-stage compounds', added;
END
$compounds$;
