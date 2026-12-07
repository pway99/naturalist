-- The hosted database's rows before the move, in the scratch schema MoveSpidersMigrationIT builds: the spider
-- subtree as main's insect JSON seeded it (araneae, thomisidae and misumessus with the vision placeholder description
-- and no common names, misumessus-oblongus with authored text, its field
-- observation with two runner-up candidates, and its photo), plus a family-level photo of the kind a vision
-- identification adds, and a butterfly with everything the script must leave alone (a feature assignment, a
-- functional role, a life stage, a citation, an observation and a photo). Also the pre-move catalog fan-in view,
-- over empty stand-ins for the plant and chemistry token views, so nothing resolves outside the scratch schema.

CREATE VIEW plant_catalog_token AS
    SELECT 'x'::text AS token, 'x'::text AS slug, true AS is_slug, 'plants'::text AS domain, 'plant-order'::text AS entity_type WHERE false;
CREATE VIEW chemistry_catalog_token AS
    SELECT 'x'::text AS token, 'x'::text AS slug, true AS is_slug, 'chemistry'::text AS domain, 'compound'::text AS entity_type WHERE false;
CREATE VIEW catalog_search_token AS
          SELECT token, slug, is_slug, domain, entity_type FROM insect_catalog_token
UNION ALL SELECT token, slug, is_slug, domain, entity_type FROM plant_catalog_token
UNION ALL SELECT token, slug, is_slug, domain, entity_type FROM chemistry_catalog_token;

-- ── The spiders ───────────────────────────────────────────────────────────────────────────────
INSERT INTO insect_order (name, taxonomic_order, placed_in, description_preschool, description_elementary,
                          description_secondary, description_university)
VALUES ('araneae', 'Araneae', NULL, 'Identified via vision — description pending.', 'Identified via vision — description pending.', 'Identified via vision — description pending.', 'Identified via vision — description pending.');
INSERT INTO insect_family (name, order_id, taxonomic_family, placed_in, description_preschool, description_elementary,
                           description_secondary, description_university)
SELECT 'thomisidae', id, 'Thomisidae', NULL, 'Identified via vision — description pending.', 'Identified via vision — description pending.', 'Identified via vision — description pending.', 'Identified via vision — description pending.' FROM insect_order WHERE name = 'araneae';
INSERT INTO insect_genus (name, family_id, taxonomic_genus, placed_in, description_preschool, description_elementary,
                          description_secondary, description_university)
SELECT 'misumessus', id, 'Misumessus', NULL, 'Identified via vision — description pending.', 'Identified via vision — description pending.', 'Identified via vision — description pending.', 'Identified via vision — description pending.' FROM insect_family WHERE name = 'thomisidae';
INSERT INTO insect_species (name, genus_id, epithet, placed_in, sighting_notes, description_preschool, description_elementary,
                            description_secondary, description_university)
SELECT 'misumessus-oblongus', id, 'oblongus', NULL, 'On the underside of a mallow calyx.',
       'Look at this tiny spider!', 'A Green Crab Spider.', 'An ambush predator.', 'Misumessus oblongus (Keyserling, 1880).'
FROM insect_genus WHERE name = 'misumessus';
INSERT INTO insect_species_common_name (species_id, label, locale)
SELECT id, 'Green Crab Spider', 'en' FROM insect_species WHERE name = 'misumessus-oblongus';
-- An insects-only field the arachnid schema has no place for: dropped by the move.
INSERT INTO insect_species_habitat_zone (species_id, zone)
SELECT id, 'MEADOW' FROM insect_species WHERE name = 'misumessus-oblongus';

INSERT INTO insect_observation (id, observed_by, subject_rank, subject, observed_on, notes, location,
                                identification_confidence, identification_evidence)
VALUES ('019f5f92-64d7-797a-832f-bf56b8556939', 'patrick-way', 'SPECIES', 'misumessus-oblongus',
        '2026-07-14T07:40:57.434149Z', 'Found on a zinnia near passion fruit', 'Sacramento Valley, CA',
        0.78, 'Bright yellow-green globose abdomen; crab-like lateral leg posture.');
INSERT INTO insect_observation_candidate (observation_id, ordinal, scientific_name, common_name, confidence)
VALUES ('019f5f92-64d7-797a-832f-bf56b8556939', 0, 'Misumena vatia', 'Goldenrod Crab Spider', 0.15),
       ('019f5f92-64d7-797a-832f-bf56b8556939', 1, 'Mecaphesa species', 'Running Crab Spider', 0.07);
INSERT INTO insect_image (id, parent_rank, parent_name, date_added, resource_name, observation_id)
VALUES ('019f5f92-64d7-797a-8330-562960aafb5c', 'SPECIES', 'misumessus-oblongus', '2026-07-14T07:40:57.431415Z',
        '019f5f92-05e3-72ec-bc50-e6acdb7b9af4.jpg', '019f5f92-64d7-797a-832f-bf56b8556939'),
       ('019f6000-0000-7000-8000-000000000001', 'FAMILY', 'thomisidae', '2026-08-01T10:00:00Z',
        '019f6000-0000-7000-8000-0000000000aa.jpg', NULL);

-- ── A butterfly, which stays in insects ────────────────────────────────────────────────────────
INSERT INTO insect_order (name, taxonomic_order, placed_in, description_preschool, description_elementary,
                          description_secondary, description_university)
VALUES ('lepidoptera', 'Lepidoptera', 'holometabola', 'd', 'd', 'd', 'd');
INSERT INTO insect_family (name, order_id, taxonomic_family, placed_in, description_preschool, description_elementary,
                           description_secondary, description_university)
SELECT 'nymphalidae', id, 'Nymphalidae', NULL, 'd', 'd', 'd', 'd' FROM insect_order WHERE name = 'lepidoptera';
INSERT INTO insect_genus (name, family_id, taxonomic_genus, placed_in, description_preschool, description_elementary,
                          description_secondary, description_university)
SELECT 'danaus', id, 'Danaus', NULL, 'd', 'd', 'd', 'd' FROM insect_family WHERE name = 'nymphalidae';
INSERT INTO insect_species (name, genus_id, epithet, placed_in, description_preschool, description_elementary,
                            description_secondary, description_university)
SELECT 'danaus-plexippus', id, 'plexippus', NULL, 'd', 'd', 'd', 'd' FROM insect_genus WHERE name = 'danaus';
INSERT INTO insect_species_common_name (species_id, label, locale)
SELECT id, 'Monarch', 'en' FROM insect_species WHERE name = 'danaus-plexippus';

INSERT INTO insect_feature (id, value) VALUES ('019f6000-0000-7000-8000-000000000f01', 'orange wings veined in black');
INSERT INTO insect_feature_assignment (id, feature_id, rank, rank_name, ordinal)
VALUES ('019f6000-0000-7000-8000-000000000fa1', '019f6000-0000-7000-8000-000000000f01', 'SPECIES', 'danaus-plexippus', 0);
INSERT INTO insect_functional_role (id, parent_rank, parent_name, beneficial)
VALUES ('019f6000-0000-7000-8000-000000000e01', 'SPECIES', 'danaus-plexippus', true);
INSERT INTO insect_life_stage (name, stage_kind, parent_rank, parent_name, description_preschool, description_elementary,
                               description_secondary, description_university)
VALUES ('danaus-plexippus-larva', 'LARVA', 'SPECIES', 'danaus-plexippus', 'd', 'd', 'd', 'd');

INSERT INTO citation (name, kind, title, authority_source_id, authority_source_display_name, authority_url)
VALUES ('eol-danaus-plexippus', 'WEB_PAGE', 'Danaus plexippus', 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/1');
INSERT INTO citation_association (id, citation_id, subject_domain, subject_rank, subject_name, note)
SELECT '019f6000-0000-7000-8000-000000000c01', id, 'insects', 'SPECIES', 'danaus-plexippus', NULL
FROM citation WHERE name = 'eol-danaus-plexippus';

INSERT INTO insect_observation (id, observed_by, subject_rank, subject, observed_on)
VALUES ('019f6000-0000-7000-8000-000000000b01', 'patrick-way', 'SPECIES', 'danaus-plexippus', '2026-08-02T10:00:00Z');
INSERT INTO insect_image (id, parent_rank, parent_name, date_added, resource_name, observation_id)
VALUES ('019f6000-0000-7000-8000-000000000b02', 'SPECIES', 'danaus-plexippus', '2026-08-02T10:00:00Z',
        '019f6000-0000-7000-8000-0000000000bb.jpg', '019f6000-0000-7000-8000-000000000b01');
