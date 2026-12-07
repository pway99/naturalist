-- One-off: move the spiders out of insects into arachnids in a database db-init built before the arachnids domain
-- (2026-12-06). Runbook: docs/runbooks/local-stack.md, "Moving the spiders to arachnids (one-off)".
--
-- It is one DO block, so it is one statement and one transaction: it either moves everything or changes nothing,
-- with or without psql's --single-transaction.
--
-- What moves: the araneae order, every insect family under it, every genus and species below those (found by
-- query, not a fixed list, because vision identifications may have added ranks since the seed), their common names,
-- every insect observation whose subject is one of them (with its runner-up candidates; an observation is also the
-- naturalist's collection entry, so collections move with it), and every insect image whose parent is one of them.
-- Order placed_in becomes 'arachnida'; family hunting_strategy is set from the family (thomisidae AMBUSH, lycosidae
-- ACTIVE_PURSUIT, araneidae WEB_BUILDER); species hunting_strategy is NULL (inherits the family's). What arachnids
-- has no place for is dropped: the insects-only species fields and child rows (chemical defense, voltinism, habitat,
-- requirements, garden, beneficial, ecology, protected stages, supporting plants) and placed_in below the order; a
-- NOTICE "dropped, ..." counts the child rows (supporting plants, habitat zones and layers, protected stages) left behind.
-- Where araneae, thomisidae or misumessus still holds the vision placeholder description at all four levels, it gets the
-- arachnids seed's authored text (thomisidae also its sighting notes, and its common name when it has none). The
-- seed's other families, lycosidae and araneidae, are added whole from the seed where the moved subtree has none of
-- that name, and araneae gets the seed's common name when it has none.
--
-- It refuses (RAISE EXCEPTION, nothing changed) when anything it cannot move refers to a moved rank: a feature
-- assignment, a functional role, a life stage (or another life stage's parasitoid host), a library citation, an
-- image of a moved observation whose parent stays in insects or the other way round, a family with no known hunting
-- strategy, or arachnid tables that already exist. Every reason found is named in the one error.
--
-- It prints a NOTICE "move-photo <resource_name>" for each moved image: deploy/migrations/2026-12-06-move-spider-photos.sh
-- takes those lines and moves each photo and its tile from <images root>/insects/ to <images root>/arachnids/.
--
-- The tables, indexes and view it creates are those of domains/arachnids/arachnids-repository-rdbms/src/main/resources/
-- schema/arachnids.sql (without its DROPs), and the catalog fan-in view is apps/test-db-seeder's schema/catalog.sql,
-- so db-init's drift check passes afterwards. Tested by MoveSpidersMigrationIT.

DO $move$
DECLARE
    araneae_id  BIGINT;
    placeholder CONSTANT TEXT := 'Identified via vision — description pending.';
    problems    TEXT[] := ARRAY[]::TEXT[];
    found_text  TEXT;
    photo       RECORD;
    seeded_families INTEGER := 0;
BEGIN
    SELECT id INTO araneae_id FROM insect_order WHERE name = 'araneae';
    IF araneae_id IS NULL THEN
        RAISE EXCEPTION 'Nothing to move: insect_order has no araneae (already moved?). Nothing was changed.';
    END IF;
    IF to_regclass('arachnid_order') IS NOT NULL THEN
        problems := problems || 'arachnid_order already exists: this database already holds the arachnids tables'::TEXT;
    END IF;

    -- ── The subtree, by query ──────────────────────────────────────────────────────────────────────
    CREATE TEMP TABLE spider_rank ON COMMIT DROP AS
              SELECT 'ORDER'::TEXT AS rank, o.name::TEXT AS name FROM insect_order o WHERE o.id = araneae_id
    UNION ALL SELECT 'FAMILY', f.name FROM insect_family f WHERE f.order_id = araneae_id
    UNION ALL SELECT 'GENUS', g.name
              FROM insect_genus g JOIN insect_family f ON g.family_id = f.id WHERE f.order_id = araneae_id
    UNION ALL SELECT 'SPECIES', s.name
              FROM insect_species s JOIN insect_genus g ON s.genus_id = g.id JOIN insect_family f ON g.family_id = f.id
              WHERE f.order_id = araneae_id;

    CREATE TEMP TABLE spider_observation ON COMMIT DROP AS
        SELECT o.id FROM insect_observation o JOIN spider_rank r ON o.subject_rank = r.rank AND o.subject = r.name;

    CREATE TEMP TABLE spider_image ON COMMIT DROP AS
        SELECT i.id, i.resource_name, i.observation_id,
               EXISTS (SELECT 1 FROM spider_rank r WHERE r.rank = i.parent_rank AND r.name = i.parent_name) AS spider_parent
        FROM insect_image i
        WHERE EXISTS (SELECT 1 FROM spider_rank r WHERE r.rank = i.parent_rank AND r.name = i.parent_name)
           OR i.observation_id IN (SELECT id FROM spider_observation);

    -- ── What it cannot move ────────────────────────────────────────────────────────────────────────
    SELECT string_agg(name, ', ' ORDER BY name) INTO found_text
    FROM insect_family WHERE order_id = araneae_id AND name NOT IN ('thomisidae', 'lycosidae', 'araneidae');
    IF found_text IS NOT NULL THEN
        problems := problems || ('insect_family with no known hunting strategy (add it to the CASE in this script): ' || found_text);
    END IF;

    SELECT string_agg(DISTINCT rank_name, ', ') INTO found_text
    FROM insect_feature_assignment WHERE rank_name IN (SELECT name FROM spider_rank);
    IF found_text IS NOT NULL THEN
        problems := problems || ('insect_feature_assignment on ' || found_text);
    END IF;

    SELECT string_agg(DISTINCT parent_name, ', ') INTO found_text
    FROM insect_functional_role WHERE parent_name IN (SELECT name FROM spider_rank);
    IF found_text IS NOT NULL THEN
        problems := problems || ('insect_functional_role on ' || found_text);
    END IF;

    SELECT string_agg(name || ' of ' || parent_name, ', ' ORDER BY name) INTO found_text
    FROM insect_life_stage WHERE parent_name IN (SELECT name FROM spider_rank);
    IF found_text IS NOT NULL THEN
        problems := problems || ('insect_life_stage ' || found_text);
    END IF;

    SELECT string_agg(DISTINCT h.species_name, ', ') INTO found_text
    FROM insect_life_stage_parasitoid_host h WHERE h.species_name IN (SELECT name FROM spider_rank);
    IF found_text IS NOT NULL THEN
        problems := problems || ('insect_life_stage_parasitoid_host naming ' || found_text);
    END IF;

    SELECT string_agg(DISTINCT subject_name, ', ') INTO found_text
    FROM citation_association WHERE subject_domain = 'insects' AND subject_name IN (SELECT name FROM spider_rank);
    IF found_text IS NOT NULL THEN
        problems := problems || ('citation_association (library) on ' || found_text);
    END IF;

    SELECT string_agg(i.resource_name, ', ' ORDER BY i.resource_name) INTO found_text
    FROM spider_image i
    WHERE NOT i.spider_parent
       OR (i.observation_id IS NOT NULL AND i.observation_id NOT IN (SELECT id FROM spider_observation));
    IF found_text IS NOT NULL THEN
        problems := problems || ('insect_image whose parent and observation are not both spiders: ' || found_text);
    END IF;

    IF cardinality(problems) > 0 THEN
        RAISE EXCEPTION E'Refusing to move the spiders; nothing was changed:\n  %', array_to_string(problems, E'\n  ');
    END IF;

    -- ── The arachnids tables (schema/arachnids.sql, without its DROPs) ─────────────────────────────
    CREATE TABLE arachnid_order (
        id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
        name                   VARCHAR(64)  NOT NULL UNIQUE,
        taxonomic_order        VARCHAR(128) NOT NULL,
        placed_in              VARCHAR(64),
        description_preschool  TEXT NOT NULL,
        description_elementary TEXT NOT NULL,
        description_secondary  TEXT NOT NULL,
        description_university  TEXT NOT NULL
    );
    CREATE TABLE arachnid_order_common_name (
        order_id BIGINT       NOT NULL REFERENCES arachnid_order(id),
        label    VARCHAR(128) NOT NULL,
        locale   VARCHAR(35)  NOT NULL,
        PRIMARY KEY (order_id, label, locale)
    );
    CREATE TABLE arachnid_family (
        id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
        name                   VARCHAR(64)  NOT NULL UNIQUE,
        order_id               BIGINT       NOT NULL REFERENCES arachnid_order(id),
        taxonomic_family       VARCHAR(128) NOT NULL,
        hunting_strategy       VARCHAR(32)  NOT NULL,
        sighting_notes         TEXT,
        description_preschool  TEXT NOT NULL,
        description_elementary TEXT NOT NULL,
        description_secondary  TEXT NOT NULL,
        description_university  TEXT NOT NULL
    );
    CREATE TABLE arachnid_family_common_name (
        family_id BIGINT       NOT NULL REFERENCES arachnid_family(id),
        label     VARCHAR(128) NOT NULL,
        locale    VARCHAR(35)  NOT NULL,
        PRIMARY KEY (family_id, label, locale)
    );
    CREATE TABLE arachnid_genus (
        id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
        name                   VARCHAR(64)  NOT NULL UNIQUE,
        family_id              BIGINT       NOT NULL REFERENCES arachnid_family(id),
        taxonomic_family       VARCHAR(128) NOT NULL,
        taxonomic_genus        VARCHAR(128) NOT NULL,
        description_preschool  TEXT NOT NULL,
        description_elementary TEXT NOT NULL,
        description_secondary  TEXT NOT NULL,
        description_university  TEXT NOT NULL
    );
    CREATE TABLE arachnid_genus_common_name (
        genus_id BIGINT       NOT NULL REFERENCES arachnid_genus(id),
        label    VARCHAR(128) NOT NULL,
        locale   VARCHAR(35)  NOT NULL,
        PRIMARY KEY (genus_id, label, locale)
    );
    CREATE TABLE arachnid_species (
        id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
        name                   VARCHAR(64)  NOT NULL UNIQUE,
        genus_id               BIGINT       NOT NULL REFERENCES arachnid_genus(id),
        epithet                VARCHAR(128) NOT NULL,
        hunting_strategy       VARCHAR(32),
        sighting_notes         TEXT,
        description_preschool  TEXT NOT NULL,
        description_elementary TEXT NOT NULL,
        description_secondary  TEXT NOT NULL,
        description_university  TEXT NOT NULL
    );
    CREATE TABLE arachnid_species_common_name (
        species_id BIGINT       NOT NULL REFERENCES arachnid_species(id),
        label      VARCHAR(128) NOT NULL,
        locale     VARCHAR(35)  NOT NULL,
        PRIMARY KEY (species_id, label, locale)
    );
    CREATE TABLE arachnid_observation (
        id                       UUID PRIMARY KEY,
        observed_by              VARCHAR(128) NOT NULL,
        subject_rank             VARCHAR(16)  NOT NULL,
        subject                  VARCHAR(64)  NOT NULL,
        observed_on              TIMESTAMPTZ  NOT NULL,
        notes                    TEXT,
        location                 TEXT,
        area_lat                 INTEGER,
        area_lon                 INTEGER,
        identification_confidence DOUBLE PRECISION,
        identification_evidence  TEXT,
        CONSTRAINT arachnid_observation_area_pair CHECK ((area_lat IS NULL) = (area_lon IS NULL))
    );
    CREATE TABLE arachnid_observation_candidate (
        observation_id  UUID             NOT NULL REFERENCES arachnid_observation(id),
        ordinal         INTEGER          NOT NULL,
        scientific_name TEXT             NOT NULL,
        common_name     TEXT,
        confidence      DOUBLE PRECISION,
        PRIMARY KEY (observation_id, ordinal)
    );
    CREATE TABLE arachnid_image (
        id             UUID PRIMARY KEY,
        parent_rank    VARCHAR(16)  NOT NULL,
        parent_name    VARCHAR(64)  NOT NULL,
        date_added     TIMESTAMPTZ  NOT NULL,
        resource_name  VARCHAR(255) NOT NULL,
        observation_id UUID REFERENCES arachnid_observation(id)
    );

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
    UNION ALL SELECT cn.label, s.name, false, 'arachnids', 'arachnid-species' FROM arachnid_species_common_name cn JOIN arachnid_species s ON cn.species_id = s.id;

    CREATE INDEX IF NOT EXISTS arachnid_order_name_trgm   ON arachnid_order   USING gin (lower(name) public.gin_trgm_ops);
    CREATE INDEX IF NOT EXISTS arachnid_family_name_trgm  ON arachnid_family  USING gin (lower(name) public.gin_trgm_ops);
    CREATE INDEX IF NOT EXISTS arachnid_genus_name_trgm   ON arachnid_genus   USING gin (lower(name) public.gin_trgm_ops);
    CREATE INDEX IF NOT EXISTS arachnid_species_name_trgm ON arachnid_species USING gin (lower(name) public.gin_trgm_ops);
    CREATE INDEX IF NOT EXISTS arachnid_species_cn_trgm   ON arachnid_species_common_name USING gin (lower(label) public.gin_trgm_ops);
    CREATE INDEX IF NOT EXISTS arachnid_order_taxo_trgm    ON arachnid_order   USING gin (lower(taxonomic_order)  public.gin_trgm_ops);
    CREATE INDEX IF NOT EXISTS arachnid_family_taxo_trgm   ON arachnid_family  USING gin (lower(taxonomic_family) public.gin_trgm_ops);
    CREATE INDEX IF NOT EXISTS arachnid_genus_taxo_trgm    ON arachnid_genus   USING gin (lower(taxonomic_genus)  public.gin_trgm_ops);
    CREATE INDEX IF NOT EXISTS arachnid_species_epithet_trgm ON arachnid_species USING gin (lower(epithet)        public.gin_trgm_ops);
    CREATE INDEX IF NOT EXISTS arachnid_order_cn_trgm      ON arachnid_order_common_name  USING gin (lower(label) public.gin_trgm_ops);
    CREATE INDEX IF NOT EXISTS arachnid_family_cn_trgm     ON arachnid_family_common_name USING gin (lower(label) public.gin_trgm_ops);
    CREATE INDEX IF NOT EXISTS arachnid_genus_cn_trgm      ON arachnid_genus_common_name  USING gin (lower(label) public.gin_trgm_ops);

    -- ── Copy the rows across ───────────────────────────────────────────────────────────────────────
    INSERT INTO arachnid_order (name, taxonomic_order, placed_in, description_preschool, description_elementary,
                                description_secondary, description_university)
    SELECT name, taxonomic_order, 'arachnida', description_preschool, description_elementary,
           description_secondary, description_university
    FROM insect_order WHERE id = araneae_id;
    INSERT INTO arachnid_order_common_name (order_id, label, locale)
    SELECT ao.id, cn.label, cn.locale
    FROM insect_order_common_name cn JOIN arachnid_order ao ON ao.name = 'araneae'
    WHERE cn.order_id = araneae_id;

    INSERT INTO arachnid_family (name, order_id, taxonomic_family, hunting_strategy, sighting_notes, description_preschool,
                                 description_elementary, description_secondary, description_university)
    SELECT f.name, ao.id, f.taxonomic_family,
           CASE f.name WHEN 'thomisidae' THEN 'AMBUSH' WHEN 'lycosidae' THEN 'ACTIVE_PURSUIT' WHEN 'araneidae' THEN 'WEB_BUILDER' END,
           NULL, f.description_preschool, f.description_elementary, f.description_secondary, f.description_university
    FROM insect_family f JOIN arachnid_order ao ON ao.name = 'araneae'
    WHERE f.order_id = araneae_id;
    INSERT INTO arachnid_family_common_name (family_id, label, locale)
    SELECT af.id, cn.label, cn.locale
    FROM insect_family_common_name cn JOIN insect_family f ON cn.family_id = f.id JOIN arachnid_family af ON af.name = f.name;

    INSERT INTO arachnid_genus (name, family_id, taxonomic_family, taxonomic_genus, description_preschool,
                                description_elementary, description_secondary, description_university)
    SELECT g.name, af.id, af.taxonomic_family, g.taxonomic_genus, g.description_preschool, g.description_elementary,
           g.description_secondary, g.description_university
    FROM insect_genus g JOIN insect_family f ON g.family_id = f.id JOIN arachnid_family af ON af.name = f.name;
    INSERT INTO arachnid_genus_common_name (genus_id, label, locale)
    SELECT ag.id, cn.label, cn.locale
    FROM insect_genus_common_name cn JOIN insect_genus g ON cn.genus_id = g.id JOIN arachnid_genus ag ON ag.name = g.name;

    INSERT INTO arachnid_species (name, genus_id, epithet, hunting_strategy, sighting_notes, description_preschool,
                                  description_elementary, description_secondary, description_university)
    SELECT s.name, ag.id, s.epithet, NULL, s.sighting_notes, s.description_preschool, s.description_elementary,
           s.description_secondary, s.description_university
    FROM insect_species s JOIN insect_genus g ON s.genus_id = g.id JOIN arachnid_genus ag ON ag.name = g.name;
    INSERT INTO arachnid_species_common_name (species_id, label, locale)
    SELECT asp.id, cn.label, cn.locale
    FROM insect_species_common_name cn JOIN insect_species s ON cn.species_id = s.id JOIN arachnid_species asp ON asp.name = s.name;

    INSERT INTO arachnid_observation (id, observed_by, subject_rank, subject, observed_on, notes, location, area_lat,
                                      area_lon, identification_confidence, identification_evidence)
    SELECT id, observed_by, subject_rank, subject, observed_on, notes, location, area_lat, area_lon,
           identification_confidence, identification_evidence
    FROM insect_observation WHERE id IN (SELECT id FROM spider_observation);
    INSERT INTO arachnid_observation_candidate (observation_id, ordinal, scientific_name, common_name, confidence)
    SELECT observation_id, ordinal, scientific_name, common_name, confidence
    FROM insect_observation_candidate WHERE observation_id IN (SELECT id FROM spider_observation);
    INSERT INTO arachnid_image (id, parent_rank, parent_name, date_added, resource_name, observation_id)
    SELECT id, parent_rank, parent_name, date_added, resource_name, observation_id
    FROM insect_image WHERE id IN (SELECT id FROM spider_image);

    -- ── Authored text in place of the vision placeholder ───────────────────────────────────────────
    -- Seeded from main's insect JSON, araneae, thomisidae and misumessus hold the placeholder a vision identification
    -- writes. Where a row still holds it at all four levels, it gets the authored text of the arachnids seed
    -- (arachnids-repository-test's arachnid-orders/families/genera.json; MoveSpidersMigrationIT keeps the two equal);
    -- thomisidae also gets its sighting notes, and its common name when it has none. A row edited away from the
    -- placeholder is left as it is.
    UPDATE arachnid_order SET
        description_preschool = 'Spiders have eight legs and two parts to their body, and no wings and no antennae. They make silk, and some spin it into webs. Spiders use their pointy fangs to catch bugs to eat. That makes them very helpful in the garden!',
        description_elementary = 'Spiders are the arachnids called Araneae. Every spider has eight legs and a body in two parts: a front part that holds the legs, eyes and mouth, and a rounded back part. Unlike insects, spiders have no antennae and no wings. All spiders make silk from little spinning tubes at the end of the body. Some use it for webs, and others use it for egg sacs, safety lines or wrapping up prey. Nearly all spiders have a pair of fangs, called chelicerae, that inject venom to calm their prey, and they are almost never dangerous to people. In a garden, spiders eat huge numbers of insects, including many pests.',
        description_secondary = 'Araneae is the order of spiders, with more than fifty thousand described species. The spider body plan separates them from insects at a glance: eight walking legs rather than six, two body sections (the cephalothorax, or prosoma, and the abdomen, or opisthosoma) rather than three, and no antennae or wings. Their mouthparts are a pair of chelicerae ending in fangs, which in almost all species deliver venom from glands to subdue prey, and a pair of leg-like pedipalps that sense and handle food and, in males, carry sperm. Silk is spun from spinnerets at the tip of the abdomen and serves many uses: webs, egg sacs, draglines, burrow linings. Spiders digest prey externally, liquefying it with enzymes before drinking it. Hunting styles run from web-building to ambush to active pursuit, and these styles are recorded at family level in this catalog.',
        description_university = 'Order Araneae (Chelicerata: Arachnida) comprises over 52,000 described species in more than 130 families, and is a dominant terrestrial arthropod predator. Diagnostic synapomorphies include abdominal spinnerets with spigots connected to silk glands, male pedipalps modified as secondary copulatory organs, and cheliceral venom glands in the great majority of species. The body is tagmatised into a prosoma and opisthosoma joined by a narrow pedicel, with no antennae, and with extraoral digestion followed by suction feeding. The order divides into the Mesothelae and the Opisthothelae, the latter comprising the Mygalomorphae (including tarantulas) and the Araneomorphae, to which almost all garden spiders belong. Foraging ecology varies from capture webs to sit-and-wait ambush to cursorial pursuit, and the order exerts substantial top-down pressure on insect populations, which is why spider-friendly structure (mulch, ground cover, undisturbed margins) is a recognised conservation biological control practice.'
    WHERE name = 'araneae'
      AND description_preschool = placeholder
      AND description_elementary = placeholder
      AND description_secondary = placeholder
      AND description_university = placeholder;
    UPDATE arachnid_family SET
        description_preschool = 'Crab spiders can walk sideways like a crab. They hide inside flowers and wait for bees and flies to come visit. Some can even change colour to match the flower they are sitting on!',
        description_elementary = 'Crab spiders sit perfectly still inside or on flowers and wait for insects to land. They can move sideways like a crab, which is how they got their name. Some species can slowly change colour from white to yellow to match the flower they are sitting on. They catch bees, flies, and butterflies that visit the flower. While they do catch some pollinators, they are overall part of a balanced garden food web and help keep insect populations in balance.',
        description_secondary = 'Thomisidae (crab spiders) are ambush predators specialised for floral hunting. Females of flower-dwelling species (especially Misumena vatia and related genera) can undergo physiological colour change between white and yellow via guanine pigment redistribution over 10–14 days, matching Asteraceae and Apiaceae flower heads. They do not build webs; prey capture relies entirely on ambush from concealment. Prey includes bees, flies, wasps, and butterflies. Crab spiders occupy a complex ecological position: as pollinators are among their prey, their net effect on pollination services depends on density. At natural densities in structurally complex gardens, their selective pressure on pollinator behaviour may actually improve pollination efficiency by driving pollinators to visit more flowers per foraging bout. Eggs are laid in leaf folds and guarded by the female.',
        description_university = 'Family Thomisidae (Araneae) — specialist floral ambush predators. In the garden, documented on Asteraceae flower heads and dill umbels, April 2026. Colour-change physiology: guanine pigment sequestration in ommochrome-containing cells in the integument creates the colour change capacity in Misumena and allied genera; change rate is temperature-dependent (faster at 25°C than 15°C). Prey capture mechanism: forelegs I and II are adapted for rapid grasping — reaction time to prey contact is 30–50 ms; venom (neurotoxic, rapidly immobilising) is injected at the prey cervical region, exploiting arthropod neuroanatomy. Ecological impact modelling: at densities below 1 individual per 10 flowers, net pollinator-visit rate to the patch is not significantly reduced; above this threshold, avoidance learning by bees reduces floral visitation rate. Current garden density appears below threshold — no management intervention warranted.',
        sighting_notes = 'Observed on Asteraceae flowers and dill umbels, April 2026. Colour-change individual (cream-yellow) documented on dill flower head. Natural ambush predator — no intervention warranted.'
    WHERE name = 'thomisidae'
      AND description_preschool = placeholder
      AND description_elementary = placeholder
      AND description_secondary = placeholder
      AND description_university = placeholder;
    IF FOUND AND NOT EXISTS (SELECT 1 FROM arachnid_family_common_name cn JOIN arachnid_family af ON cn.family_id = af.id
                            WHERE af.name = 'thomisidae') THEN
        INSERT INTO arachnid_family_common_name (family_id, label, locale)
        SELECT id, 'crab spiders', 'en' FROM arachnid_family WHERE name = 'thomisidae';
    END IF;
    UPDATE arachnid_genus SET
        description_preschool = 'Misumessus spiders are little crab spiders that hide in flowers. They are often bright green or yellow so they blend in with the leaves. They sit very still and wait for a bug to come close.',
        description_elementary = 'Misumessus is a small genus of crab spiders. Like all crab spiders they do not spin webs to catch food. They hide on flowers and leaves and grab insects that land nearby, holding their front legs wide open like a crab. Their colors, often green or yellow, help them blend in, so you may only spot one when it moves. One species, the green crab spider, lives in gardens across much of North America.',
        description_secondary = 'Misumessus is a genus of Thomisidae, the crab spiders, with species in the Americas. Members share the family''s body plan: a flattened, broad body held low, with the first two pairs of legs longer and stouter than the rest and held out sideways for grabbing prey. They are sit-and-wait ambush predators that use crypsis, usually on flowers or foliage, and take prey (often pollinating insects) larger than themselves with a fast bite of venom. Because they do not build webs, they are found by searching blossoms and the undersides of leaves. Colour is typically green to yellow-green, matching vegetation.',
        description_university = 'Misumessus Banks, 1904 (Thomisidae: Thomisinae) is a small New World genus of ambush-predatory crab spiders. The genus conforms to thomisid morphology: laterigrade legs with enlarged anterior pairs I and II bearing ventral spination for prey capture, a relatively simple eye arrangement with limited acuity, and reliance on rapid cheliceral envenomation of prey frequently exceeding the spider''s own mass. They forage by crypsis on inflorescences and foliage, with body colour in the green to yellow-green range, and they act as intraguild predators of pollinators and other floral visitors. The best-known species, Misumessus oblongus, is widely distributed across North America.'
    WHERE name = 'misumessus'
      AND description_preschool = placeholder
      AND description_elementary = placeholder
      AND description_secondary = placeholder
      AND description_university = placeholder;

    -- ── The seed's families the subtree lacks ──────────────────────────────────────────────────────
    -- Main's insect JSON held only thomisidae under araneae; the arachnids seed also holds lycosidae and araneidae.
    -- Each is added whole from the seed (arachnid-families.json; MoveSpidersMigrationIT keeps the two equal) where
    -- the moved subtree has no family of that name; one it already holds moved above, as it was. The refusal of an
    -- unknown family looked at the insects subtree only, so these never reach it.
    INSERT INTO arachnid_family (name, order_id, taxonomic_family, hunting_strategy, sighting_notes, description_preschool,
                                 description_elementary, description_secondary, description_university)
    SELECT 'lycosidae', ao.id, 'Lycosidae', 'ACTIVE_PURSUIT',
           'Abundant in the garden — multiple adults observed during ground search at dusk, April 2026. Female with egg sac observed under flat stone at north bed margin. Nocturnal hunter; daytime refugia under stones and coarse mulch.',
           'Wolf spiders are big brown furry spiders that run along the ground very fast. Mother wolf spiders carry their babies on their backs! They hunt insects at night and protect the garden.',
           'Wolf spiders are large, fast-running spiders that do not build webs. Instead, they chase down insects on the ground — like tiny wolves hunting prey. They eat cutworms, beetles, and many other garden pests. If you look carefully at the soil at dusk you might see their eyes glow when you shine a light on them. Wolf spiders are completely harmless to people and are excellent garden hunters.',
           'Lycosidae (wolf spiders) are cursorial hunters that rely on speed and acute vision rather than webs. They are the most abundant large ground-dwelling predatory arachnid in the garden, foraging across the soil surface and through mulch layers. Prey: arthropod generalists including beetle larvae (cutworms, wireworms), dipteran pupae, small ground beetles, and crickets. Maternal care is exceptional among arachnids: females carry their egg sac attached to spinnerets, then carry spiderlings on the abdomen for 1–2 weeks post-hatching, improving juvenile survival rates. The large posterior median eyes (characteristic of Lycosidae) give acute nocturnal low-light vision. Population density tracks prey availability and is suppressed by broad-spectrum insecticide application and soil disturbance.',
           'Family Lycosidae (Araneae) — the dominant cursorial predatory arachnid in the garden, confirmed by April 2026 ground search. Foraging ecology: ambush-and-pursuit hybrid strategy; females with egg sacs or spiderlings shift to pure sit-and-wait to conserve energy. Vision system: four large posterior median eyes provide acute scotopic vision at 0.01 lux; two large anterior lateral eyes and four smaller eyes provide 360° coverage — superior to virtually all arthropod visual systems for nocturnal hunting. Prey spectrum: opportunistic arthropod predation governed by encounter rate and prey size (typically 50–150% of body size); in tomato bed context this includes Agrotis spp. (cutworm) larvae, dipteran pupae, and phytophagous beetle larvae. Soil disturbance interaction: rototilling destroys lycosid burrows and maternal retreats, suppressing populations for 3–6 weeks — aligns with 21-day macropore recovery tracking in the soil domain. Pesticide constraint: highly sensitive to pyrethroid surface sprays; systemic insecticides with soil persistence eliminate foraging populations within 72 hours of application.'
    FROM arachnid_order ao
    WHERE ao.name = 'araneae'
      AND NOT EXISTS (SELECT 1 FROM arachnid_family WHERE name = 'lycosidae');
    IF FOUND THEN
        INSERT INTO arachnid_family_common_name (family_id, label, locale)
        SELECT id, 'wolf spiders', 'en' FROM arachnid_family WHERE name = 'lycosidae';
        seeded_families := seeded_families + 1;
    END IF;
    INSERT INTO arachnid_family (name, order_id, taxonomic_family, hunting_strategy, sighting_notes, description_preschool,
                                 description_elementary, description_secondary, description_university)
    SELECT 'araneidae', ao.id, 'Araneidae', 'WEB_BUILDER',
           'Juveniles and adults documented in the garden in April 2026 on trellis and fence wire at bed margins. Web placement consistent with active interception of flying pest corridor. No intervention warranted — ideal trellis positioning.',
           'Orb weaver spiders make the beautiful round webs you see in the garden with morning dew on them. They sit in the middle and wait for flies and moths to fly into the web. The spider is the web''s builder and engineer.',
           'Orb weaver spiders spin the classic circular wheel-shaped webs that you often see covered in dew in the morning. The silk is incredibly strong — stronger than steel wire of the same thickness. The spider sits in the centre or hides at the edge, feeling for vibrations when an insect flies into the web. They mostly catch flying insects like moths, flies, leafhoppers, and wasps. A new web may be spun every night. Orb weavers are completely harmless and are a beautiful sign of garden health.',
           'Araneidae (orb weavers) construct spiral orb webs with a supporting framework of non-sticky radial threads and a capture spiral of viscid (sticky) silk. The web intercepts flying insects along predictable flight corridors — garden arachnologists recommend placing orb weaver habitat features (tall perennial plant stems, fence wires, trellis) along the boundaries of vegetable beds to intercept incoming pest flights. Prey spectrum in the garden: Diptera (fungus gnats, whitefly, midges), Lepidoptera (moth pests), Hemiptera (leafhoppers, whitefly), and Hymenoptera. Web reconstruction: most species consume their web each evening, recycling amino acids, and spin a fresh web before dawn. Silk properties: the viscid spiral is coated with hygroscopic glycoproteins that maintain adhesion at >30% relative humidity.',
           'Family Araneidae (Araneae) — seasonal web-building predators in the garden. Adult populations peak June–October (California); juveniles present from April as documented in 2026 assessment. Web architecture: the stereotyped orb web is produced by a genetically encoded behavioural programme involving 7 distinct silk gland types; the viscid spiral uses aggregate gland silk coated with glycoprotein glue droplets at spacing determined by leg geometry during web construction. Silk biomechanics: major ampullate silk (framework) has tensile strength ~1.75 GPa and extensibility to 30% strain — exceptional mechanical performance explained by the β-sheet nanocrystal/amorphous protein matrix organisation. Prey detection: substrate-borne vibration transmitted through radial threads to the spider; frequency and amplitude pattern discriminates prey from wind, debris, and rival spiders. Management implication: web placement in flight corridors at bed margins provides passive interception of incoming whitefly (Trialeurodes vaporariorum) and leafhopper (Empoasca spp.) populations.'
    FROM arachnid_order ao
    WHERE ao.name = 'araneae'
      AND NOT EXISTS (SELECT 1 FROM arachnid_family WHERE name = 'araneidae');
    IF FOUND THEN
        INSERT INTO arachnid_family_common_name (family_id, label, locale)
        SELECT id, 'orb weavers', 'en' FROM arachnid_family WHERE name = 'araneidae';
        seeded_families := seeded_families + 1;
    END IF;
    -- The order's common name, from the seed (arachnid-orders.json), where it has none.
    INSERT INTO arachnid_order_common_name (order_id, label, locale)
    SELECT ao.id, 'spiders', 'en'
    FROM arachnid_order ao
    WHERE ao.name = 'araneae'
      AND NOT EXISTS (SELECT 1 FROM arachnid_order_common_name cn WHERE cn.order_id = ao.id);

    -- ── Delete them from insects, children first ───────────────────────────────────────────────────
    DELETE FROM insect_image WHERE id IN (SELECT id FROM spider_image);
    DELETE FROM insect_observation_candidate WHERE observation_id IN (SELECT id FROM spider_observation);
    DELETE FROM insect_observation WHERE id IN (SELECT id FROM spider_observation);

    CREATE TEMP TABLE spider_species ON COMMIT DROP AS
        SELECT s.id FROM insect_species s JOIN spider_rank r ON r.rank = 'SPECIES' AND r.name = s.name;
    -- What arachnids has no place for is dropped, not carried over: counted here so the log says what was lost.
    RAISE NOTICE 'dropped, insects-only and not carried over: % supporting plants, % habitat zones, % habitat layers, % protected stages',
        (SELECT count(*) FROM insect_species_supporting_plant WHERE species_id IN (SELECT id FROM spider_species)),
        (SELECT count(*) FROM insect_species_habitat_zone WHERE species_id IN (SELECT id FROM spider_species)),
        (SELECT count(*) FROM insect_species_habitat_layer WHERE species_id IN (SELECT id FROM spider_species)),
        (SELECT count(*) FROM insect_species_protected_stage WHERE species_id IN (SELECT id FROM spider_species));
    DELETE FROM insect_species_common_name WHERE species_id IN (SELECT id FROM spider_species);
    DELETE FROM insect_species_protected_stage WHERE species_id IN (SELECT id FROM spider_species);
    DELETE FROM insect_species_habitat_zone WHERE species_id IN (SELECT id FROM spider_species);
    DELETE FROM insect_species_habitat_layer WHERE species_id IN (SELECT id FROM spider_species);
    DELETE FROM insect_species_supporting_plant WHERE species_id IN (SELECT id FROM spider_species);
    DELETE FROM insect_species WHERE id IN (SELECT id FROM spider_species);

    DELETE FROM insect_genus_common_name
    WHERE genus_id IN (SELECT g.id FROM insect_genus g JOIN insect_family f ON g.family_id = f.id WHERE f.order_id = araneae_id);
    DELETE FROM insect_genus
    WHERE family_id IN (SELECT id FROM insect_family WHERE order_id = araneae_id);
    DELETE FROM insect_family_common_name
    WHERE family_id IN (SELECT id FROM insect_family WHERE order_id = araneae_id);
    DELETE FROM insect_family WHERE order_id = araneae_id;
    DELETE FROM insect_order_common_name WHERE order_id = araneae_id;
    DELETE FROM insect_order WHERE id = araneae_id;

    -- ── The catalog fan-in view (schema/catalog.sql) ───────────────────────────────────────────────
    DROP VIEW IF EXISTS catalog_search_token;
    CREATE VIEW catalog_search_token AS
              SELECT token, slug, is_slug, domain, entity_type FROM insect_catalog_token
    UNION ALL SELECT token, slug, is_slug, domain, entity_type FROM arachnid_catalog_token
    UNION ALL SELECT token, slug, is_slug, domain, entity_type FROM plant_catalog_token
    UNION ALL SELECT token, slug, is_slug, domain, entity_type FROM chemistry_catalog_token;

    -- ── Report ─────────────────────────────────────────────────────────────────────────────────────
    RAISE NOTICE 'moved: % order, % families, % genera, % species, % observations, % images',
        (SELECT count(*) FROM spider_rank WHERE rank = 'ORDER'), (SELECT count(*) FROM spider_rank WHERE rank = 'FAMILY'),
        (SELECT count(*) FROM spider_rank WHERE rank = 'GENUS'), (SELECT count(*) FROM spider_rank WHERE rank = 'SPECIES'),
        (SELECT count(*) FROM arachnid_observation), (SELECT count(*) FROM arachnid_image);
    RAISE NOTICE 'added from the arachnids seed: % families', seeded_families;
    FOR photo IN SELECT resource_name FROM spider_image ORDER BY resource_name LOOP
        RAISE NOTICE 'move-photo %', photo.resource_name;
    END LOOP;
END
$move$;
