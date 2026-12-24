-- One-off: one association per citation and ranked subject (2026-12-24). One name can stand at two ranks (the genus
-- citrus and the species citrus), and those are two subjects. The unique constraint left the rank out, so citing one
-- source on both took the first subject's association away and gave it to the second.
--
-- What changes: citation_association_citation_subject also covers subject_rank, as schema/library.sql now has it. No
-- row is changed, and it cannot fail on the rows it finds: the new constraint refuses less than the old one. Running it
-- again changes nothing.
--
-- Run it before starting the new app: until then, citing one source on both ranks is refused. Do not run
-- 2026-12-12-citation-association-unique.sql after it: that script would delete one of the two associations.
--
-- It is one DO block, so it is one statement and one transaction. It is not applied automatically; run it by hand
-- against a database initialized before 2026-12-24. New deployments get the constraint from schema/library.sql.

DO $migration$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint
                   WHERE conrelid = 'citation_association'::regclass
                     AND conname = 'citation_association_citation_subject'
                     AND pg_get_constraintdef(oid) LIKE '%subject_rank%') THEN
        ALTER TABLE citation_association
            DROP CONSTRAINT IF EXISTS citation_association_citation_subject,
            ADD CONSTRAINT citation_association_citation_subject
                UNIQUE (citation_id, subject_domain, subject_rank, subject_name);
    END IF;
END
$migration$;
