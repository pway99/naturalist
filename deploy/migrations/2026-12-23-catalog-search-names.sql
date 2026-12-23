-- One-off: the catalog search views hold every name an entry is known by (2026-12-23).
--
-- The app searches Postgres (catalog_search_token) from this release on, instead of an index it built in memory at
-- startup. That index also knew a species by its full and abbreviated scientific name ("Euschistus conspersus",
-- "E. conspersus"), a compound by its formula, and every product; this adds those rows to the four domain views, as the
-- domains' schema files define them, and the trigram indexes on the newly searched columns. Run it before starting the
-- new app: the new app also starts on the old views, but does not find those names.
--
-- It replaces views and adds indexes; no table row is read for change or written. It refuses (RAISE EXCEPTION, nothing
-- changed) when a view it replaces is missing. It is one DO block, so it is one statement and one transaction, with or
-- without psql's --single-transaction, and running it again changes nothing. It is not applied automatically; run it by
-- hand against the hosted database.

DO $names$
BEGIN
    IF to_regclass('insect_catalog_token') IS NULL OR to_regclass('arachnid_catalog_token') IS NULL
        OR to_regclass('plant_catalog_token') IS NULL OR to_regclass('chemistry_catalog_token') IS NULL THEN
        RAISE EXCEPTION 'Refusing to change the catalog search views: one of them does not exist. Nothing was changed.';
    END IF;

    CREATE OR REPLACE VIEW insect_catalog_token AS
          SELECT o.name AS token, o.name AS slug, true  AS is_slug, 'insects' AS domain, 'insect-order'   AS entity_type FROM insect_order o
    UNION ALL SELECT o.taxonomic_order, o.name, false, 'insects', 'insect-order'   FROM insect_order o
    UNION ALL SELECT cn.label, o.name, false, 'insects', 'insect-order'   FROM insect_order_common_name  cn JOIN insect_order  o ON cn.order_id  = o.id
    UNION ALL SELECT f.name, f.name, true,  'insects', 'insect-family'  FROM insect_family f
    UNION ALL SELECT f.taxonomic_family, f.name, false, 'insects', 'insect-family'  FROM insect_family f
    UNION ALL SELECT cn.label, f.name, false, 'insects', 'insect-family'  FROM insect_family_common_name cn JOIN insect_family f ON cn.family_id = f.id
    UNION ALL SELECT g.name, g.name, true,  'insects', 'insect-genus'   FROM insect_genus g
    UNION ALL SELECT g.taxonomic_genus, g.name, false, 'insects', 'insect-genus'   FROM insect_genus g
    UNION ALL SELECT cn.label, g.name, false, 'insects', 'insect-genus'   FROM insect_genus_common_name  cn JOIN insect_genus  g ON cn.genus_id  = g.id
    UNION ALL SELECT s.name, s.name, true,  'insects', 'insect-species' FROM insect_species s
    UNION ALL SELECT s.epithet, s.name, false, 'insects', 'insect-species' FROM insect_species s
    UNION ALL SELECT (g.taxonomic_genus || ' ' || s.epithet)::varchar, s.name, false, 'insects', 'insect-species' FROM insect_species s JOIN insect_genus g ON s.genus_id = g.id
    UNION ALL SELECT (left(g.taxonomic_genus, 1) || '. ' || s.epithet)::varchar, s.name, false, 'insects', 'insect-species' FROM insect_species s JOIN insect_genus g ON s.genus_id = g.id
    UNION ALL SELECT cn.label, s.name, false, 'insects', 'insect-species' FROM insect_species_common_name cn JOIN insect_species s ON cn.species_id = s.id;

    CREATE OR REPLACE VIEW arachnid_catalog_token AS
          SELECT o.name AS token, o.name AS slug, true  AS is_slug, 'arachnids' AS domain, 'arachnid-order'   AS entity_type FROM arachnid_order o
    UNION ALL SELECT o.taxonomic_order, o.name, false, 'arachnids', 'arachnid-order'   FROM arachnid_order o
    UNION ALL SELECT cn.label, o.name, false, 'arachnids', 'arachnid-order'   FROM arachnid_order_common_name  cn JOIN arachnid_order  o ON cn.order_id  = o.id
    UNION ALL SELECT f.name, f.name, true,  'arachnids', 'arachnid-family'  FROM arachnid_family f
    UNION ALL SELECT f.taxonomic_family, f.name, false, 'arachnids', 'arachnid-family'  FROM arachnid_family f
    UNION ALL SELECT cn.label, f.name, false, 'arachnids', 'arachnid-family'  FROM arachnid_family_common_name cn JOIN arachnid_family f ON cn.family_id = f.id
    UNION ALL SELECT g.name, g.name, true,  'arachnids', 'arachnid-genus'   FROM arachnid_genus g
    UNION ALL SELECT g.taxonomic_genus, g.name, false, 'arachnids', 'arachnid-genus'   FROM arachnid_genus g
    UNION ALL SELECT cn.label, g.name, false, 'arachnids', 'arachnid-genus'   FROM arachnid_genus_common_name  cn JOIN arachnid_genus  g ON cn.genus_id  = g.id
    UNION ALL SELECT s.name, s.name, true,  'arachnids', 'arachnid-species' FROM arachnid_species s
    UNION ALL SELECT s.epithet, s.name, false, 'arachnids', 'arachnid-species' FROM arachnid_species s
    UNION ALL SELECT (g.taxonomic_genus || ' ' || s.epithet)::varchar, s.name, false, 'arachnids', 'arachnid-species' FROM arachnid_species s JOIN arachnid_genus g ON s.genus_id = g.id
    UNION ALL SELECT (left(g.taxonomic_genus, 1) || '. ' || s.epithet)::varchar, s.name, false, 'arachnids', 'arachnid-species' FROM arachnid_species s JOIN arachnid_genus g ON s.genus_id = g.id
    UNION ALL SELECT cn.label, s.name, false, 'arachnids', 'arachnid-species' FROM arachnid_species_common_name cn JOIN arachnid_species s ON cn.species_id = s.id;

    CREATE OR REPLACE VIEW plant_catalog_token AS
          SELECT o.name AS token, o.name AS slug, true  AS is_slug, 'plants' AS domain, 'plant-order'   AS entity_type FROM plant_order o
    UNION ALL SELECT o.taxonomic_order, o.name, false, 'plants', 'plant-order'   FROM plant_order o
    UNION ALL SELECT cn.label, o.name, false, 'plants', 'plant-order'   FROM plant_order_common_name  cn JOIN plant_order  o ON cn.order_id  = o.id
    UNION ALL SELECT f.name, f.name, true,  'plants', 'plant-family'  FROM plant_family f
    UNION ALL SELECT f.taxonomic_family, f.name, false, 'plants', 'plant-family'  FROM plant_family f
    UNION ALL SELECT cn.label, f.name, false, 'plants', 'plant-family'  FROM plant_family_common_name cn JOIN plant_family f ON cn.family_id = f.id
    UNION ALL SELECT g.name, g.name, true,  'plants', 'plant-genus'   FROM plant_genus g
    UNION ALL SELECT g.taxonomic_genus, g.name, false, 'plants', 'plant-genus'   FROM plant_genus g
    UNION ALL SELECT cn.label, g.name, false, 'plants', 'plant-genus'   FROM plant_genus_common_name  cn JOIN plant_genus  g ON cn.genus_id  = g.id
    UNION ALL SELECT s.name, s.name, true,  'plants', 'plant-species' FROM plant_species s
    UNION ALL SELECT s.epithet, s.name, false, 'plants', 'plant-species' FROM plant_species s
    UNION ALL SELECT (g.taxonomic_genus || ' ' || s.epithet)::varchar, s.name, false, 'plants', 'plant-species' FROM plant_species s JOIN plant_genus g ON s.genus_id = g.id
    UNION ALL SELECT (left(g.taxonomic_genus, 1) || '. ' || s.epithet)::varchar, s.name, false, 'plants', 'plant-species' FROM plant_species s JOIN plant_genus g ON s.genus_id = g.id
    UNION ALL SELECT cn.label, s.name, false, 'plants', 'plant-species' FROM plant_species_common_name cn JOIN plant_species s ON cn.species_id = s.id;

    CREATE OR REPLACE VIEW chemistry_catalog_token AS
          SELECT name AS token, name AS slug, true AS is_slug, 'chemistry' AS domain, 'element' AS entity_type FROM element
    UNION ALL SELECT symbol,      name, false, 'chemistry', 'element'  FROM element
    UNION ALL SELECT name,        name, true,  'chemistry', 'compound' FROM compound
    UNION ALL SELECT common_name, name, false, 'chemistry', 'compound' FROM compound
    UNION ALL SELECT formula,     name, false, 'chemistry', 'compound' FROM compound
    UNION ALL SELECT name,        name, true,  'chemistry', 'product'  FROM product
    UNION ALL SELECT display_name, name, false, 'chemistry', 'product' FROM product;

    CREATE INDEX IF NOT EXISTS compound_formula_trgm ON compound USING gin (lower(formula) public.gin_trgm_ops);
    CREATE INDEX IF NOT EXISTS product_name_trgm    ON product  USING gin (lower(name) public.gin_trgm_ops);
    CREATE INDEX IF NOT EXISTS product_display_trgm ON product  USING gin (lower(display_name) public.gin_trgm_ops);

    RAISE NOTICE 'catalog search views: scientific names, compound formulas and products added';
END
$names$;
