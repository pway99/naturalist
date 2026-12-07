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
-- ACTIVE_PURSUIT, araneidae WEB_BUILDER, salticidae AMBUSH); species hunting_strategy is NULL (inherits the family's). What arachnids
-- has no place for is dropped: the insects-only species fields and child rows (chemical defense, voltinism, habitat,
-- requirements, garden, beneficial, ecology, protected stages, supporting plants) and placed_in below the order; a
-- NOTICE "dropped, ..." counts the child rows (supporting plants, habitat zones and layers, protected stages) left behind.
-- Where araneae, thomisidae or misumessus still holds the vision placeholder description at all four levels, it gets the
-- arachnids seed's authored text (thomisidae also its sighting notes, and its common name when it has none). The
-- seed's other families, lycosidae and araneidae, are added whole from the seed where the moved subtree has none of
-- that name, and araneae gets the seed's common name when it has none. So are the seed's other real taxa: the orders
-- opiliones, pseudoscorpiones and mesostigmata, the family salticidae, the genera argiope, pardosa and phidippus, and
-- their species argiope-aurantia, pardosa-milvina and phidippus-audax.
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
    seeded_orders   INTEGER := 0;
    seeded_families INTEGER := 0;
    seeded_genera   INTEGER := 0;
    seeded_species  INTEGER := 0;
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
    FROM insect_family WHERE order_id = araneae_id AND name NOT IN ('thomisidae', 'lycosidae', 'araneidae', 'salticidae');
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
           CASE f.name WHEN 'thomisidae' THEN 'AMBUSH' WHEN 'lycosidae' THEN 'ACTIVE_PURSUIT' WHEN 'araneidae' THEN 'WEB_BUILDER' WHEN 'salticidae' THEN 'AMBUSH' END,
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

    -- ── The seed's other orders, family, genera and species ────────────────────────────────────────
    -- Real taxa the arachnids seed holds beyond the spiders that moved (arachnid-*.json; MoveSpidersMigrationIT keeps
    -- them equal), each added whole where the database has none of that name, parents first. Written by hand from
    -- the seed would drift, so this block was generated from it.
    INSERT INTO arachnid_order (name, taxonomic_order, placed_in, description_preschool, description_elementary,
                                 description_secondary, description_university)
    SELECT 'opiliones', 'Opiliones', 'arachnida',
           'Harvestmen look like spiders with very long, thin legs, but their body is one round little ball. They cannot spin webs and they have no venom. They wander around at night looking for tiny bits of food.',
           'Harvestmen, often called daddy longlegs, are arachnids but not spiders. Their body looks like one small oval, because the front and back parts are joined together without a narrow waist. They have eight very long legs and only two eyes, which sit on a little bump on top. Harvestmen make no silk and have no venom glands, so they cannot spin webs or bite to poison. They eat small insects, dead animals, fallen fruit and fungus. If a bird grabs one by the leg, the leg can come off so the harvestman can escape.',
           'Opiliones, the harvestmen, are an order of arachnids with more than 6,500 described species. They differ from spiders in several ways: the prosoma and opisthosoma are broadly joined, so the body appears as a single unit; there is a single pair of eyes, usually on a raised tubercle; and there are no silk glands and no venom glands. The second pair of legs is often the longest and works as a pair of feelers. Unlike most arachnids, harvestmen can swallow small solid particles, not only liquids. They are omnivores and scavengers, taking small soft-bodied arthropods, carrion, plant material and fungi. Many species defend themselves with scent glands that release bad-smelling secretions, and they can drop a leg to escape a predator (autotomy); a lost leg does not grow back.',
           'Order Opiliones (Chelicerata: Arachnida) comprises over 6,500 described species in four suborders: Cyphophthalmi, Eupnoi, Dyspnoi and Laniatores. Diagnostic features include a broad fusion of prosoma and opisthosoma without a pedicel, a single pair of median eyes typically borne on an ocularium, paired prosomal repugnatorial (scent) glands, and the absence of both silk and venom glands. The chelicerae are three-segmented and chelate. Feeding is notable among arachnids for the ingestion of particulate food rather than strictly extraoral digestion followed by suction. Reproduction is by direct sperm transfer through a male intromittent organ, unusual among arachnids. Molecular phylogenies variously recover Opiliones as sister to the scorpion-pseudoscorpion lineage or in a clade with other apulmonate orders, and their placement remains an active question. In gardens, Eupnoi such as Phalangium opilio are generalist predators and scavengers of the soil surface and low vegetation, and contribute to the consumption of aphids, mites and small caterpillars.'
    WHERE NOT EXISTS (SELECT 1 FROM arachnid_order WHERE name = 'opiliones');
    IF FOUND THEN
        seeded_orders := seeded_orders + 1;
        INSERT INTO arachnid_order_common_name (order_id, label, locale)
        SELECT id, label, locale FROM arachnid_order, (VALUES ('harvestmen', 'en'), ('daddy longlegs', 'en')) AS cn(label, locale)
            WHERE name = 'opiliones';
    END IF;

    INSERT INTO arachnid_order (name, taxonomic_order, placed_in, description_preschool, description_elementary,
                                 description_secondary, description_university)
    SELECT 'pseudoscorpiones', 'Pseudoscorpiones', 'arachnida',
           'Pseudoscorpions are tiny animals that look like scorpions with big pinchers, but they have no tail and no sting. They are smaller than a grain of rice and live under bark, leaves and stones, where they catch even tinier bugs.',
           'Pseudoscorpions are very small arachnids, usually only a few millimetres long. They look like tiny scorpions because they have two large pincers in front, but they have no long tail and no stinger. Instead, many have venom in the tips of their pincers to catch prey. They live in leaf litter, under bark, in moss and sometimes in houses, where they eat mites, springtails and small insect larvae. Pseudoscorpions can spin silk from their mouthparts to make little cocoons for moulting and for winter. Some even hitch rides by holding on to the legs of flies.',
           'Pseudoscorpiones are an order of small arachnids, generally 2–8 mm long, with about 4,000 described species. They resemble scorpions in having large chelate pedipalps but lack the scorpion''s segmented tail (metasoma) and sting. In most families venom glands open through the fixed or movable finger of the pedipalp chela. Silk glands open on the chelicerae, not on the abdomen as in spiders, and the silk is used to build chambers for moulting, brooding and overwintering. Pseudoscorpions are predators of mites, springtails, small insect larvae and other soil arthropods, and are common in leaf litter, under bark and in moss. Females carry their eggs in a brood sac and nourish the developing embryos. Some species disperse by phoresy, clinging to flies, beetles or harvestmen.',
           'Order Pseudoscorpiones (Chelicerata: Arachnida) comprises roughly 4,000 described species in about 26 families. They are characterised by chelate pedipalps that in most groups (the Iocheirata) bear venom glands opening on the chela fingers, cheliceral silk glands with a spinneret (galea) on the movable cheliceral finger, an opisthosoma of twelve segments without a metasoma, and indirect sperm transfer via a stalked spermatophore. Embryonic development is matrotrophic: embryos in an external brood sac are supplied with a nutritive fluid secreted by the female''s ovarian tissue. Phylogenomic analyses support a close relationship with scorpions, although long-branch effects have made their placement unstable. Ecologically, pseudoscorpions are cryptic predators of the soil and litter microfauna, feeding on mites, Collembola and dipteran larvae, and phoretic dispersal on winged insects is documented across several families. They are favoured by undisturbed litter, mulch and bark, the same habitat structure that supports other generalist arthropod predators.'
    WHERE NOT EXISTS (SELECT 1 FROM arachnid_order WHERE name = 'pseudoscorpiones');
    IF FOUND THEN
        seeded_orders := seeded_orders + 1;
        INSERT INTO arachnid_order_common_name (order_id, label, locale)
        SELECT id, label, locale FROM arachnid_order, (VALUES ('pseudoscorpions', 'en')) AS cn(label, locale)
            WHERE name = 'pseudoscorpiones';
    END IF;

    INSERT INTO arachnid_order (name, taxonomic_order, placed_in, description_preschool, description_elementary,
                                 description_secondary, description_university)
    SELECT 'mesostigmata', 'Mesostigmata', 'arachnida',
           'Some mites are hunters. These mites are so small you need a magnifying glass to see them, and they run around on leaves and in the soil eating other tiny mites and bugs. Gardeners even buy them to protect their plants!',
           'Mesostigmata is a large group of mites. Mites are arachnids, but most are smaller than a pinhead. Many mites in this group are fast-moving hunters that live in soil, compost and on plant leaves. They eat other mites, including the spider mites that suck juice from plant leaves, as well as thrips, insect eggs and tiny worms. Because they are such good hunters, some kinds are raised in large numbers and sold to gardeners and greenhouse growers to control pests. A few kinds in this group live on other animals, like the mites that live on bees and birds.',
           'Mesostigmata is one of the largest groups of mites, with more than 11,000 described species. Its members are named for the stigmata, the breathing openings, that lie on the sides of the body between the second and fourth legs, each usually with a long groove called the peritreme. Most are free-living predators in soil, litter, compost and on plants, where they eat other mites, springtails, nematodes, thrips and insect eggs. The family Phytoseiidae is especially important in agriculture: species such as Phytoseiulus persimilis and Neoseiulus californicus are mass-reared and released to control spider mites and thrips in greenhouses and gardens. Not all mesostigmatans are predators; the group also includes parasites of birds, mammals and insects, such as the honey bee mite Varroa destructor.',
           'Mesostigmata (Acari: Parasitiformes), sometimes ranked as an order and sometimes as a suborder within Parasitiformes, comprises more than 11,000 described species in about 110 families. The diagnostic character is a pair of lateral stigmata between coxae II and IV, typically associated with elongate peritremes. The gnathosoma bears chelate-dentate chelicerae, and the dorsal idiosoma is usually covered by one or two sclerotised shields. Most taxa are free-living predators that form a key component of soil food webs, regulating populations of Collembola, nematodes, enchytraeids and other mites. The Phytoseiidae are the best-studied arthropod biological control agents after the parasitoid wasps, with generalist and specialist species (Types I–IV in the McMurtry classification) used against Tetranychidae, Eriophyoidea and thrips. Their abundance in a garden is supported by pollen as an alternative food, plant leaf domatia and the avoidance of broad-spectrum acaricides and pyrethroids. The group also includes significant parasites, notably Dermanyssus gallinae and Varroa destructor.'
    WHERE NOT EXISTS (SELECT 1 FROM arachnid_order WHERE name = 'mesostigmata');
    IF FOUND THEN
        seeded_orders := seeded_orders + 1;
        INSERT INTO arachnid_order_common_name (order_id, label, locale)
        SELECT id, label, locale FROM arachnid_order, (VALUES ('predatory mites', 'en')) AS cn(label, locale)
            WHERE name = 'mesostigmata';
    END IF;

    INSERT INTO arachnid_family (name, order_id, taxonomic_family, hunting_strategy, sighting_notes, description_preschool, description_elementary,
                                 description_secondary, description_university)
    SELECT 'salticidae', ao.id, 'Salticidae', 'AMBUSH', NULL,
           'Jumping spiders have big round eyes on the front of their face, like headlights. They do not make webs to catch food. They creep up on bugs and then jump on them! They can jump many times longer than their own body.',
           'Jumping spiders are small, often fuzzy spiders with two huge eyes on the front of the face and more eyes around the head. They have the best eyesight of any spider and can see colours and judge distance very well. Instead of building a web, a jumping spider watches an insect, sneaks closer, and then leaps onto it. Before it jumps, it attaches a silk safety line, so if it misses it can climb back up. Jumping spiders are curious and will often turn to look at you. They catch flies, caterpillars, aphids and many other garden insects.',
           'Salticidae, the jumping spiders, are the largest spider family, with more than 6,000 described species. They are visual hunters: the large anterior median eyes have a long tube-like structure with a layered retina that gives high spatial resolution and depth perception, while the other eyes detect motion across a wide field. Instead of building capture webs, salticids stalk prey, orient toward it, and jump using a rapid increase in blood pressure in the legs rather than large leg muscles. A silk dragline is attached before each jump. Males perform elaborate courtship displays with coloured chelicerae, pedipalps and legs. Jumping spiders shelter in silk retreats under bark, leaves and on walls. In gardens they take a wide range of prey, including flies, caterpillars, leafhoppers and aphids.',
           'Family Salticidae (Araneae: Araneomorphae: Dionycha) is the most species-rich spider family, with over 6,500 described species in some 650 genera. Its hallmark is a visual system of four pairs of eyes in which the enlarged anterior median (principal) eyes have a telephoto optical arrangement and a tiered retina with at least four photoreceptor layers, allowing depth perception by image defocus and high acuity within a narrow, movable field of view; the secondary eyes act as wide-field motion detectors that direct the principal eyes. Jumping is powered hydraulically by haemolymph pressure in the legs, with the fourth or third leg pair providing thrust. Salticids are stalking predators whose foraging is classed here under ambush, since the strike comes from a stationary position after a slow approach. Some lineages show flexible, planned predatory behaviour; Portia, which preys on other spiders, can take long detour routes to reach prey. Prey breadth in agricultural settings is wide, and salticids are among the most frequent spider families recorded from crop foliage.'
    FROM arachnid_order ao
    WHERE ao.name = 'araneae'
      AND NOT EXISTS (SELECT 1 FROM arachnid_family WHERE name = 'salticidae');
    IF FOUND THEN
        seeded_families := seeded_families + 1;
        INSERT INTO arachnid_family_common_name (family_id, label, locale)
        SELECT id, label, locale FROM arachnid_family, (VALUES ('jumping spiders', 'en')) AS cn(label, locale)
            WHERE name = 'salticidae';
    END IF;

    INSERT INTO arachnid_genus (name, family_id, taxonomic_family, taxonomic_genus, description_preschool, description_elementary,
                                 description_secondary, description_university)
    SELECT 'argiope', af.id, 'Araneidae', 'Argiope',
           'Argiope spiders are big orb weaver spiders, often black and yellow or striped. They hang head down in the middle of a round web, and many add a thick zigzag of white silk to it.',
           'Argiope is a group of large orb-weaving spiders found around the world. The females are often brightly coloured with yellow, black, white or silver stripes and bands. They build big round webs in sunny spots among tall plants and hang head down at the centre. Many Argiope spiders weave a thick white zigzag band of silk into the middle of the web, called a stabilimentum. Scientists still argue about what it is for: it may warn birds not to fly through the web, or it may attract insects. Argiope catch grasshoppers, flies, bees and moths.',
           'Argiope is a genus of Araneidae with about 90 species distributed worldwide, mostly in warm temperate and tropical regions. Females are large (often 15–25 mm body length) and conspicuously patterned, while males are much smaller. They build orb webs in open, sunny vegetation and rest head down at the hub, often with legs held in pairs so the spider forms an X shape. Many species add a stabilimentum, a band or cross of dense, zigzag silk, to the web. Proposed functions include deterring birds from damaging the web, attracting prey by reflecting ultraviolet light, and concealing or camouflaging the spider; the evidence differs between species. Argiope prey on a wide range of flying and jumping insects, including grasshoppers, which few other web builders can hold.',
           'Argiope Audouin, 1826 (Araneidae: Argiopinae) comprises about 90 species worldwide. Diagnostic features include a flattened, often lobed or shield-shaped opisthosoma with transverse banding, a silvery prosoma, and strong sexual size dimorphism, with males sometimes less than a fifth of the female body length; males of several species die during or shortly after mating, and genital mutilation or plugging occurs. The web is a vertical orb with a dense hub, frequently decorated with a stabilimentum of aciniform silk in linear, cruciate or discoid forms. The function of web decorations has been tested in many studies, with support for bird-avoidance (visual signalling to vertebrates) in some systems and for prey attraction through UV reflectance in others, and with costs from attracting spider-hunting predators; no single function explains the trait across the genus. Argiope are classic models for orb-weaver ecology and for silk biomechanics, and are common in gardens with tall herbaceous structure left standing through late summer.'
    FROM arachnid_family af
    WHERE af.name = 'araneidae'
      AND NOT EXISTS (SELECT 1 FROM arachnid_genus WHERE name = 'argiope');
    IF FOUND THEN
        seeded_genera := seeded_genera + 1;
        INSERT INTO arachnid_genus_common_name (genus_id, label, locale)
        SELECT id, label, locale FROM arachnid_genus, (VALUES ('garden spiders', 'en')) AS cn(label, locale)
            WHERE name = 'argiope';
    END IF;

    INSERT INTO arachnid_genus (name, family_id, taxonomic_family, taxonomic_genus, description_preschool, description_elementary,
                                 description_secondary, description_university)
    SELECT 'pardosa', af.id, 'Lycosidae', 'Pardosa',
           'Pardosa spiders are small wolf spiders with long thin legs. They run very fast over the ground in the sunshine, and the mothers carry their round white egg sacs stuck to the back of their body.',
           'Pardosa is a large group of wolf spiders, sometimes called thin-legged wolf spiders. They are small to medium-sized, brown or grey, with long spiny legs. Unlike many wolf spiders, Pardosa usually hunt during the day, running across soil, mulch and grass in sunny places. They do not build webs to catch prey. A mother Pardosa carries her egg sac attached to her spinnerets, and when the babies hatch they ride on her back. Pardosa are among the most common spiders in gardens and farm fields, where they eat many small insects.',
           'Pardosa is one of the largest genera of Lycosidae, with more than 500 species found worldwide. They are small to medium wolf spiders (about 4–10 mm) with long, spiny legs and are typically active by day, running across the soil surface, leaf litter and low vegetation in open habitats. Like all lycosids they hunt without a capture web, using vision and vibration to detect prey. Females carry their egg sac attached to the spinnerets and later carry the spiderlings on the abdomen. Pardosa are often the most abundant spiders on the ground in agricultural fields and gardens, where they prey on aphids, leafhoppers, springtails, flies and small caterpillars. Their numbers drop sharply after soil tillage and broad-spectrum insecticide sprays.',
           'Pardosa C. L. Koch, 1847 (Lycosidae: Lycosinae) is among the most speciose spider genera, with over 500 described species, and is dominant in many temperate open habitats from salt marsh and alpine meadow to arable land. Species are diurnal, cursorial predators identified largely by genital morphology (male palpal tegular apophysis and female epigyne), with many species groups difficult to separate by somatic characters. Maternal care follows the lycosid pattern: the egg sac is carried on the spinnerets and the spiderlings on the female''s dorsum. Pardosa have been widely studied in agroecosystems as generalist predators whose population density responds to habitat structure (mulch, residue and non-crop margins) and to disturbance. They are also used as model organisms for intraguild predation and for non-consumptive effects, in which predator cues alter the behaviour of prey and other predators. Their sensitivity to pyrethroids and organophosphates makes them useful indicators of pesticide impact on soil-surface predator communities.'
    FROM arachnid_family af
    WHERE af.name = 'lycosidae'
      AND NOT EXISTS (SELECT 1 FROM arachnid_genus WHERE name = 'pardosa');
    IF FOUND THEN
        seeded_genera := seeded_genera + 1;
        INSERT INTO arachnid_genus_common_name (genus_id, label, locale)
        SELECT id, label, locale FROM arachnid_genus, (VALUES ('thin-legged wolf spiders', 'en')) AS cn(label, locale)
            WHERE name = 'pardosa';
    END IF;

    INSERT INTO arachnid_genus (name, family_id, taxonomic_family, taxonomic_genus, description_preschool, description_elementary,
                                 description_secondary, description_university)
    SELECT 'phidippus', af.id, 'Salticidae', 'Phidippus',
           'Phidippus are big, fuzzy jumping spiders. Many have shiny green or blue mouthparts that sparkle in the sun. They are brave little hunters that jump onto insects.',
           'Phidippus is a group of large jumping spiders found mostly in North America. They are stocky and hairy, and many species are black with white, orange or red markings. A special feature is their chelicerae, the mouthparts in front of the fangs, which shine metallic green or blue. Phidippus hunt in the daytime on plants, fences and walls. They use their excellent eyesight to stalk insects and then pounce. They build silk sleeping bags under bark or leaves where they rest at night and lay their eggs.',
           'Phidippus is a genus of Salticidae with about 60 species, nearly all in North and Central America. They are among the largest jumping spiders, often 8–20 mm long, with a stout, hairy body and conspicuous colour patterns, frequently black with white, red or orange spots and bands. The chelicerae are typically iridescent green, blue or violet. Like other salticids they hunt by sight, stalking prey and jumping onto it, and they build dense silk retreats in which they moult, overwinter and guard eggs. Their large size lets them take prey as large as grasshoppers and moths as well as flies and caterpillars. Some species, especially red-and-black ones, are thought to mimic velvet ants (mutillid wasps), which have a painful sting.',
           'Phidippus C. L. Koch, 1846 (Salticidae: Salticinae: Dendryphantini) comprises roughly 60 species, with its greatest diversity in the southern United States and Mexico. Edwards'' revision divided the genus into species groups based on male palpal and female epigynal structure and colour pattern. Members are large-bodied dendryphantines with iridescent chelicerae, dense setal scales forming colour patterns, and in several species striking sexual dichromatism. Colour patterns in some species groups have been interpreted as Batesian mimicry of Mutillidae. Phidippus are generalist diurnal predators of foliage and structural surfaces, building tubular silk nests used for moulting, overwintering and brooding; P. audax and P. johnsoni have been widely used in studies of salticid vision, predatory decision-making and jumping biomechanics. In agricultural systems they are recorded as predators of lepidopteran larvae and hemipterans on crop foliage.'
    FROM arachnid_family af
    WHERE af.name = 'salticidae'
      AND NOT EXISTS (SELECT 1 FROM arachnid_genus WHERE name = 'phidippus');
    IF FOUND THEN
        seeded_genera := seeded_genera + 1;
    END IF;

    INSERT INTO arachnid_species (name, genus_id, epithet, hunting_strategy, sighting_notes, description_preschool, description_elementary,
                                 description_secondary, description_university)
    SELECT 'argiope-aurantia', ag.id, 'aurantia', NULL, NULL,
           'The yellow garden spider is big, with a black and yellow body. It builds a large round web in sunny gardens and adds a white zigzag in the middle. It sits upside down and waits for grasshoppers and flies.',
           'The yellow garden spider, Argiope aurantia, is one of the biggest and easiest spiders to spot in late summer gardens across North America. The female has a black and bright yellow abdomen and long black-and-orange legs. She builds a large round web among tall flowers or tomato plants and hangs head down at the centre, usually with a thick white zigzag of silk above and below her. If disturbed, she shakes the web hard so it is hard for a bird to grab her. In autumn she makes round, brown, papery egg sacs; the spiderlings hatch inside but stay there until spring.',
           'Argiope aurantia, the yellow garden spider or black-and-yellow garden spider, is a large orb weaver found throughout much of North America and into Central America. Females reach about 19–28 mm in body length, while males are much smaller at about 5–9 mm. The female''s abdomen is egg-shaped with bold black and yellow markings; the prosoma is covered in silvery hairs. Webs are built in sunny, sheltered spots among tall herbaceous plants and can be more than half a metre across, typically with a vertical zigzag stabilimentum. When threatened the spider may pump the web vigorously or drop to the ground. Adults are most visible from late summer into autumn. Females produce one or more brown, pear-shaped egg sacs; spiderlings hatch in autumn but overwinter inside the sac and disperse in spring.',
           'Argiope aurantia Lucas, 1833 (Araneidae) is a Nearctic and northern Neotropical orb weaver with extreme sexual size dimorphism. Males mature earlier, build small webs near or in the female''s web, and mate at most twice: males commonly die during or soon after copulation, a form of terminal investment that limits each male to one female. The stabilimentum in this species is usually a linear zigzag above and below the hub, and juveniles often build a discoid form; experimental studies in A. aurantia have supported both a bird-avoidance and a prey-attraction role. The species takes prey across a wide size range, including Orthoptera and Hymenoptera that exceed the spider''s mass, immobilising them by wrapping before the bite. Egg sacs with a tough outer layer protect overwintering spiderlings from desiccation and parasitoids, though some egg-sac predators and parasitoids specialise on them. In gardens it favours tall, unmown herbaceous structure and is a conspicuous indicator of low-disturbance management.'
    FROM arachnid_genus ag
    WHERE ag.name = 'argiope'
      AND NOT EXISTS (SELECT 1 FROM arachnid_species WHERE name = 'argiope-aurantia');
    IF FOUND THEN
        seeded_species := seeded_species + 1;
        INSERT INTO arachnid_species_common_name (species_id, label, locale)
        SELECT id, label, locale FROM arachnid_species, (VALUES ('Yellow Garden Spider', 'en'), ('Black-and-yellow Garden Spider', 'en')) AS cn(label, locale)
            WHERE name = 'argiope-aurantia';
    END IF;

    INSERT INTO arachnid_species (name, genus_id, epithet, hunting_strategy, sighting_notes, description_preschool, description_elementary,
                                 description_secondary, description_university)
    SELECT 'pardosa-milvina', ag.id, 'milvina', NULL, NULL,
           'This is a small brown wolf spider that runs fast over the soil in fields and gardens. The mother spider carries her babies on her back.',
           'Pardosa milvina is a small wolf spider from eastern North America. It is brown and grey with light stripes and is only about half a centimetre long. It hunts in the daytime, running over bare soil, mulch and short plants near water and in farm fields and gardens. It does not make a web. A mother spider carries a round egg sac stuck to the end of her body, and when the babies hatch they climb on her back. This spider eats many small insects, such as springtails, aphids and tiny flies.',
           'Pardosa milvina is a small wolf spider (about 4–6 mm) of eastern and central North America. It is common in open, disturbed habitats such as stream banks, pond margins, lawns, gardens and crop fields, and is often the most numerous wolf spider on the soil surface of soybean and corn fields. It is a diurnal hunter that runs down prey on the ground, feeding on springtails, aphids, small flies and other soft-bodied arthropods. Females carry the egg sac attached to the spinnerets and then carry the spiderlings. Because it is abundant and easy to keep, P. milvina is one of the most studied spiders in agricultural ecology, especially in research on how predators interact with each other and how the presence of a larger predator changes its behaviour.',
           'Pardosa milvina (Hentz, 1844) (Lycosidae) is a small, eurytopic wolf spider of the eastern Nearctic and a dominant member of the cursorial predator guild in North American row crops. Its ecology has been studied in detail in the context of intraguild predation with the larger lycosid Tigrosa helluo (formerly Hogna helluo): P. milvina reduces activity, shifts microhabitat and alters foraging when exposed to silk and excreta cues of the larger predator, a well-documented non-consumptive effect that can cascade to its prey. Experiments have also shown sublethal effects of insecticides on its locomotion and prey capture. Population density increases with surface residue and mulch, which provide refuge and support detrital prey such as Collembola, linking it to the brown food web. Its abundance, tolerance of disturbance and ease of culture have made it a standard laboratory model for predator–prey behaviour in spiders.'
    FROM arachnid_genus ag
    WHERE ag.name = 'pardosa'
      AND NOT EXISTS (SELECT 1 FROM arachnid_species WHERE name = 'pardosa-milvina');
    IF FOUND THEN
        seeded_species := seeded_species + 1;
    END IF;

    INSERT INTO arachnid_species (name, genus_id, epithet, hunting_strategy, sighting_notes, description_preschool, description_elementary,
                                 description_secondary, description_university)
    SELECT 'phidippus-audax', ag.id, 'audax', NULL, NULL,
           'The bold jumping spider is black and fuzzy with white spots and shiny green fangs. It looks at you with its big eyes and then jumps onto insects to catch them.',
           'The bold jumping spider, Phidippus audax, is one of the most common jumping spiders in North America. It is black and hairy, usually with a white or orange spot in the middle of its back and white stripes on its legs. Its chelicerae, the mouthparts in front of the fangs, shine bright metallic green or blue. It hunts in the daytime on plants, fences, walls and tree trunks, using its large front eyes to judge exactly how far to jump. Bold jumping spiders are not dangerous to people and are good helpers in the garden, eating caterpillars, flies and beetles.',
           'Phidippus audax, the bold jumping spider (also called the daring jumping spider), is a widespread North American salticid, introduced to Hawaii. Adults are about 8–15 mm long, black with a large central white, yellow or orange spot on the abdomen, smaller paired spots, and banded legs; the chelicerae are iridescent green or blue. It hunts by day on vegetation and structures, stalking prey and jumping onto it with a safety dragline attached. Prey includes caterpillars, flies, grasshoppers, beetles and other spiders, often larger than the spider itself. It builds a dense silk retreat for moulting, overwintering and egg-laying. It is one of the most studied jumping spiders, used in research on vision, prey choice and the mechanics of jumping.',
           'Phidippus audax (Hentz, 1845) (Salticidae: Dendryphantini) is distributed from southern Canada through the United States into northern Mexico, with introduced populations in Hawaii. It is a large-bodied, generalist visual predator whose principal eyes give it high acuity and depth perception over a narrow field, combined with wide-field motion detection by the secondary eyes, allowing prey to be detected, identified and approached from distances of many body lengths. Jump trajectory is adjusted to target distance, and laboratory studies with P. audax have characterised take-off kinematics, the role of the dragline in stabilising flight, and the visual cues used to choose prey. Its diet breadth on crop foliage includes lepidopteran larvae such as corn earworm and cabbage looper, as well as other natural enemies, so its net effect in biological control depends on intraguild predation. Its tolerance of anthropogenic habitats makes it one of the most frequently encountered spiders on buildings and garden structures.'
    FROM arachnid_genus ag
    WHERE ag.name = 'phidippus'
      AND NOT EXISTS (SELECT 1 FROM arachnid_species WHERE name = 'phidippus-audax');
    IF FOUND THEN
        seeded_species := seeded_species + 1;
        INSERT INTO arachnid_species_common_name (species_id, label, locale)
        SELECT id, label, locale FROM arachnid_species, (VALUES ('Bold Jumping Spider', 'en'), ('Daring Jumping Spider', 'en')) AS cn(label, locale)
            WHERE name = 'phidippus-audax';
    END IF;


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
    RAISE NOTICE 'added from the arachnids seed: % orders, % families, % genera, % species',
        seeded_orders, seeded_families, seeded_genera, seeded_species;
    FOR photo IN SELECT resource_name FROM spider_image ORDER BY resource_name LOOP
        RAISE NOTICE 'move-photo %', photo.resource_name;
    END LOOP;
END
$move$;
