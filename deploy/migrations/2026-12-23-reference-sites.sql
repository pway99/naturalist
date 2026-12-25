-- One-off: add the table of the sites a model's suggested reference page may point to (2026-12-23, identification
-- injection hardening). It creates reference_site exactly as
-- domains/library/library-repository-rdbms/src/main/resources/schema/library.sql defines it (without its DROP), so
-- db-init's drift check passes afterwards, and inserts the three sites library/reference-sites.json holds: EOL,
-- iNaturalist and Wikipedia. The administrator edits the list at /admin/reference-sites from then on.
--
-- Refuses, and changes nothing, when reference_site already exists, so it never brings back a site the administrator
-- removed; it touches no other object. It is not applied automatically; run it by hand against the hosted database
-- before deploying the build that reads the list. Tested by ReferenceSitesMigrationIT.

DO $sites$
BEGIN
    IF to_regclass('reference_site') IS NOT NULL THEN
        RAISE EXCEPTION 'Refusing to add the reference sites: reference_site already exists. Nothing was changed.';
    END IF;

    CREATE TABLE reference_site (
        id   UUID PRIMARY KEY,
        host VARCHAR(253) NOT NULL,
        CONSTRAINT reference_site_host UNIQUE (host)
    );

    INSERT INTO reference_site (id, host) VALUES
        ('019f0001-b001-7001-8001-b00000000001', 'eol.org'),
        ('019f0001-b002-7002-8002-b00000000002', 'inaturalist.org'),
        ('019f0001-b003-7003-8003-b00000000003', 'wikipedia.org');
END
$sites$;
