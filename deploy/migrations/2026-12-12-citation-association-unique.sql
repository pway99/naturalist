-- One-off: one association per citation and subject (2026-12-12). An identification whose insect transaction failed
-- after the library had committed its citation association left a second, identical association when it was retried,
-- because nothing in Postgres refused it; the schema now does (citation_association_citation_subject in
-- schema/library.sql), matching the test store's citationName+subject constraint.
--
-- What changes: of each set of associations sharing a citation and subject, the earliest (lowest UUIDv7 id) is kept
-- and the others are deleted; then the unique constraint is added. Running it again changes nothing.
--
-- It is one DO block, so it is one statement and one transaction. It is not applied automatically; run it by hand
-- against a database initialized before 2026-12-12. New deployments and the standing test database get the
-- constraint from schema/library.sql.

DO $migration$
BEGIN
    DELETE FROM citation_association ca
    USING citation_association keep
    WHERE keep.citation_id = ca.citation_id
      AND keep.subject_domain = ca.subject_domain
      AND keep.subject_name = ca.subject_name
      AND keep.id < ca.id;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'citation_association_citation_subject') THEN
        ALTER TABLE citation_association
            ADD CONSTRAINT citation_association_citation_subject UNIQUE (citation_id, subject_domain, subject_name);
    END IF;
END
$migration$;
