-- One-off: add the index behind a zone's network (2026-12-17). A zone's page opens its plant-visitor network, which reads
-- one naturalist's sightings in one zone; sighting_naturalist_zone_idx on (observed_by, zone_id) serves that read. It is
-- created exactly as domains/ecology/ecology-repository-rdbms/src/main/resources/schema/ecology.sql defines it, so
-- db-init's drift check passes afterwards. It changes no data.
--
-- Idempotent: CREATE INDEX IF NOT EXISTS, so it is safe to run twice. It touches no other object. It is not applied
-- automatically; run it by hand against the hosted database before deploying the build that opens the zone network.

DO $index$
BEGIN
    IF to_regclass('sighting') IS NULL THEN
        RAISE EXCEPTION 'Refusing to add the sighting zone index: sighting does not exist. Nothing was changed.';
    END IF;

    CREATE INDEX IF NOT EXISTS sighting_naturalist_zone_idx ON sighting (observed_by, zone_id);

    RAISE NOTICE 'sighting_naturalist_zone_idx is in place';
END
$index$;
