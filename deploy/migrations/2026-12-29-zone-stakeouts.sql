-- One-off: a stakeout may watch a zone instead of an organism (2026-12-29).
--
-- On stakeout, the target columns (target_domain, target_rank, target_name) become nullable, and the check
-- stakeout_target_or_zone holds each row to a whole target, or to no target and a zone. On stakeout_find, the subject
-- columns, kind and count become nullable, the columns words and looked_where are added, and the check
-- stakeout_find_visitor_or_spotted holds each row to a visitor or to something spotted. All as ecology.sql defines
-- them. It changes no stored data: every existing row is an organism's stakeout or its visitor, and passes both checks.
--
-- Running it again changes nothing. It refuses (RAISE EXCEPTION, nothing changed) when one of the tables is missing. It
-- is one DO block, so it is one statement and one transaction: it either makes every change or none. It touches no other
-- table. Stop the app first. It is not applied automatically; run it by hand against the hosted database. The previous
-- build cannot read a zone's stakeout, and its db-init refuses the changed columns, so take a dump first and restore it
-- to go back (docs/runbooks/local-stack.md). Tested by ZoneStakeoutsMigrationIT.

DO $zone$
BEGIN
    IF to_regclass('stakeout') IS NULL OR to_regclass('stakeout_find') IS NULL THEN
        RAISE EXCEPTION 'Refusing to change the stakeouts: stakeout or stakeout_find does not exist. Nothing was changed.';
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = current_schema() AND table_name = 'stakeout_find'
                 AND column_name = 'words') THEN
        RAISE NOTICE 'stakeout_find already has the words column: nothing was changed';
        RETURN;
    END IF;

    ALTER TABLE stakeout
        ALTER COLUMN target_domain DROP NOT NULL,
        ALTER COLUMN target_rank DROP NOT NULL,
        ALTER COLUMN target_name DROP NOT NULL,
        ADD CONSTRAINT stakeout_target_or_zone CHECK (
            (target_domain IS NOT NULL AND target_rank IS NOT NULL AND target_name IS NOT NULL)
            OR (target_domain IS NULL AND target_rank IS NULL AND target_name IS NULL
                AND target_count IS NULL AND target_stage IS NULL AND zone_id IS NOT NULL));
    ALTER TABLE stakeout_find
        ALTER COLUMN subject_domain DROP NOT NULL,
        ALTER COLUMN subject_rank DROP NOT NULL,
        ALTER COLUMN subject_name DROP NOT NULL,
        ALTER COLUMN kind DROP NOT NULL,
        ALTER COLUMN count DROP NOT NULL,
        ADD COLUMN words        VARCHAR(200),
        ADD COLUMN looked_where VARCHAR(16),
        ADD CONSTRAINT stakeout_find_visitor_or_spotted CHECK (
            (kind IS NOT NULL AND count IS NOT NULL AND words IS NULL AND looked_where IS NULL
                AND subject_domain IS NOT NULL AND subject_rank IS NOT NULL AND subject_name IS NOT NULL)
            OR (kind IS NULL AND (
                (subject_domain IS NOT NULL AND subject_rank IS NOT NULL AND subject_name IS NOT NULL)
                OR (subject_domain IS NULL AND subject_rank IS NULL AND subject_name IS NULL AND words IS NOT NULL))));
    RAISE NOTICE 'stakeout and stakeout_find now hold zone stakeouts; no row was changed';
END
$zone$;
