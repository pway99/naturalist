-- One-off: the armour text and the mimics (2026-12-30, naturalist app step 3). Runbook: docs/runbooks/local-stack.md,
-- "Correcting the armour text and the mimics (one-off)".
--
-- What changes:
--   * insect_life_stage gains the four chemistry_description_* columns and their CHECK, as schema/insects.sql has them;
--   * the pipevine swallowtail's larva gets the text that explains its armour, unless it already has one;
--   * one sentence about mimics is replaced in the description_secondary of the swallowtail (insect_species) and of the
--     California pipevine (plant_species). Only that sentence: the words around it stay as they are.
-- The new words are those of the catalogue files. A text that has neither the old sentence nor the new one was edited, so
-- it is left alone and named in a NOTICE, as is a row the database does not hold. Running it again changes nothing.
--
-- Run it before starting the new version, whose db-init refuses a database without the columns, and after the catalogue
-- text catch-up (docs/plans/2026-12-30-catalogue-text-catch-up-plan.md), which knows a text by its exact old words.
--
-- It is one DO block, so it is one statement and one transaction. It is not applied automatically; run it by hand
-- against a database initialized before 2026-12-30. Tested by ArmourTextAndMimicsMigrationIT.

DO $migration$
DECLARE
    larva_text   TEXT[] := ARRAY[
        'The caterpillar eats leaves that taste horrible. The horrible taste stays in its body, even when it is a butterfly. Birds learn to leave it alone.',
        'The caterpillars eat pipevine leaves and keep the plant''s poison in their bodies. It stays with them in the chrysalis and in the butterfly, and the mother passes some into her eggs. Birds that taste one learn to leave the rest alone.',
        'The larvae take aristolochic acids from Aristolochia leaves and keep them, a process called sequestration. The acids survive the change from caterpillar to butterfly, and the female passes some into her eggs, so every stage is defended. Red eggs, red-spiked caterpillars and blue-sheened wings warn predators. Only the chrysalis hides instead.',
        'Larvae sequester aristolochic acids I and II from Aristolochia foliage into hemolymph and integument. The compounds are retained through metamorphosis, expressed in adult wing scales, hemolymph and integument, and transferred maternally to the egg chorion, so all four stages are defended. Eggs, larvae and adults are aposematic; the pupa is cryptic but still defended. Naive avian predators show strong aversive learning after a first encounter.'];
    held_text    TEXT[];
    correction   RECORD;
    held         TEXT;
    updated      INTEGER := 0;
    right_before INTEGER := 0;
    not_found    INTEGER := 0;
BEGIN
    IF to_regclass('insect_life_stage') IS NULL OR to_regclass('insect_species') IS NULL
            OR to_regclass('plant_species') IS NULL THEN
        RAISE EXCEPTION 'Refusing to correct the armour text and the mimics: insect_life_stage, insect_species or plant_species does not exist. Nothing was changed.';
    END IF;

    ALTER TABLE insect_life_stage
        ADD COLUMN IF NOT EXISTS chemistry_description_preschool  TEXT,
        ADD COLUMN IF NOT EXISTS chemistry_description_elementary TEXT,
        ADD COLUMN IF NOT EXISTS chemistry_description_secondary  TEXT,
        ADD COLUMN IF NOT EXISTS chemistry_description_university TEXT;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint
                   WHERE conrelid = 'insect_life_stage'::regclass
                     AND conname = 'insect_life_stage_chemistry_description_whole') THEN
        ALTER TABLE insect_life_stage
            ADD CONSTRAINT insect_life_stage_chemistry_description_whole CHECK (
                num_nonnulls(chemistry_description_preschool, chemistry_description_elementary,
                             chemistry_description_secondary, chemistry_description_university) IN (0, 4));
    END IF;

    SELECT ARRAY[chemistry_description_preschool, chemistry_description_elementary,
                 chemistry_description_secondary, chemistry_description_university]
    INTO held_text
    FROM insect_life_stage
    WHERE name = 'battus-philenor-larva' AND chemistry_role IS NOT NULL;
    IF held_text = larva_text THEN
        right_before := right_before + 1;
    ELSIF held_text[1] IS NULL AND held_text IS NOT NULL THEN
        UPDATE insect_life_stage
        SET chemistry_description_preschool  = larva_text[1],
            chemistry_description_elementary = larva_text[2],
            chemistry_description_secondary  = larva_text[3],
            chemistry_description_university = larva_text[4]
        WHERE name = 'battus-philenor-larva';
        updated := updated + 1;
    ELSE
        not_found := not_found + 1;
        RAISE NOTICE 'left alone: insect_life_stage battus-philenor-larva, chemistry_description';
    END IF;

    FOR correction IN
        SELECT * FROM (VALUES
            ('insect_species', 'battus-philenor',
             'Adults exhibit iridescent blue hindwing colouration that serves as a warning signal reinforced by multiple unrelated species mimicking the pattern (Battus mimicry complex including Papilio troilus and Limenitis arthemis).',
             'Adults exhibit iridescent blue hindwing colouration that serves as a warning signal. Elsewhere in its range unrelated species copy the pattern (the Battus mimicry complex, including Papilio troilus and Limenitis arthemis); no mimics have evolved in California.'),
            ('plant_species', 'aristolochia-californica',
             'This chemical defence is mimicked by several co-occurring butterfly species (Spicebush Swallowtail, Black Swallowtail).',
             'Elsewhere in the butterfly''s range, harmless species such as the Spicebush Swallowtail and Black Swallowtail copy its warning colours. In California none is known to.')
        ) AS listed (table_name, entry, old_words, new_words)
    LOOP
        EXECUTE format('SELECT description_secondary FROM %I WHERE name = $1', correction.table_name)
        INTO held USING correction.entry;
        IF position(correction.old_words IN held) > 0 THEN
            EXECUTE format('UPDATE %I SET description_secondary = replace(description_secondary, $1, $2) WHERE name = $3',
                           correction.table_name)
            USING correction.old_words, correction.new_words, correction.entry;
            updated := updated + 1;
        ELSIF position(correction.new_words IN held) > 0 THEN
            right_before := right_before + 1;
        ELSE
            not_found := not_found + 1;
            RAISE NOTICE 'left alone: % %, description_secondary', correction.table_name, correction.entry;
        END IF;
    END LOOP;

    RAISE NOTICE '% texts updated, % already right, % not found', updated, right_before, not_found;
END
$migration$;
