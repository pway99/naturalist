-- One-off: compound temperatures are recorded in Celsius (2026-12-29). The five temperature columns of compound held
-- Fahrenheit.
--
-- What changes: each column is renamed from _temp_f to _temp_c, as schema/chemistry.sql now has it, and its values are
-- converted to Celsius with one decimal place, as the catalog now has them. A page shows the same whole degrees
-- Fahrenheit as before.
--
-- Running it again changes nothing: it converts only while the _temp_f columns are there.
--
-- Stop the app first, and start the new version after it: the old version reads the old columns and the new version the
-- new ones.
--
-- It is one DO block, so it is one statement and one transaction. It is not applied automatically; run it by hand
-- against a database initialized before 2026-12-29. New deployments get the columns from schema/chemistry.sql.

DO $migration$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_attribute
               WHERE attrelid = 'compound'::regclass
                 AND attname = 'volatilization_min_effective_temp_f'
                 AND NOT attisdropped) THEN
        ALTER TABLE compound RENAME COLUMN volatilization_min_effective_temp_f TO volatilization_min_effective_temp_c;
        ALTER TABLE compound RENAME COLUMN volatilization_max_safe_temp_f TO volatilization_max_safe_temp_c;
        ALTER TABLE compound RENAME COLUMN volatilization_optimal_temp_f TO volatilization_optimal_temp_c;
        ALTER TABLE compound RENAME COLUMN safety_min_application_temp_f TO safety_min_application_temp_c;
        ALTER TABLE compound RENAME COLUMN safety_max_application_temp_f TO safety_max_application_temp_c;

        UPDATE compound
        SET volatilization_min_effective_temp_c = round((volatilization_min_effective_temp_c - 32) * 5 / 9, 1),
            volatilization_max_safe_temp_c = round((volatilization_max_safe_temp_c - 32) * 5 / 9, 1),
            volatilization_optimal_temp_c = round((volatilization_optimal_temp_c - 32) * 5 / 9, 1),
            safety_min_application_temp_c = round((safety_min_application_temp_c - 32) * 5 / 9, 1),
            safety_max_application_temp_c = round((safety_max_application_temp_c - 32) * 5 / 9, 1);
    END IF;
END
$migration$;
