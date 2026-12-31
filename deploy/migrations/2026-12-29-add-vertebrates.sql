-- One-off: add the vertebrates, birds and reptiles first, to a database db-init built before them (2026-12-29).
-- Runbook: docs/runbooks/local-stack.md, "Adding the vertebrates (one-off)".
--
-- It creates the vertebrates tables, view and indexes as
-- domains/vertebrates/vertebrates-repository-rdbms/src/main/resources/schema/vertebrates.sql defines them, loads the 26
-- species with their genera, families, orders and facts, and the citations that name their sources, as the seed JSON
-- holds them, and adds the domain to the view catalog_search_token.
--
-- It refuses (RAISE EXCEPTION, nothing changed) when a vertebrates table or one of the citations already exists, or when
-- the vertebrate clades are missing: run 2026-12-29-add-vertebrate-clades.sql first. It is one DO block, so it either
-- adds everything or changes nothing. It is not applied automatically; run it by hand before starting a build that
-- composes the vertebrates. Tested by AddVertebratesMigrationIT.

DO $vertebrates$
DECLARE
    existing TEXT;
    loaded   BIGINT;
BEGIN
    IF to_regclass('vertebrate_order') IS NOT NULL THEN
        RAISE EXCEPTION 'Refusing to add the vertebrates: vertebrate_order already exists. Nothing was changed.';
    END IF;
    IF (SELECT count(*) FROM clade WHERE name IN ('aves', 'reptilia', 'serpentes')) < 3 THEN
        RAISE EXCEPTION 'Refusing to add the vertebrates: run 2026-12-29-add-vertebrate-clades.sql first. Nothing was changed.';
    END IF;
    SELECT string_agg(name, ', ' ORDER BY name) INTO existing
    FROM citation
    WHERE name IN ('animal-diversity-web-apodiformes',
                   'animal-diversity-web-passeriformes',
                   'animal-diversity-web-columbiformes',
                   'animal-diversity-web-piciformes',
                   'animal-diversity-web-strigiformes',
                   'wikipedia-accipitriformes',
                   'animal-diversity-web-charadriiformes',
                   'animal-diversity-web-galliformes',
                   'animal-diversity-web-anseriformes',
                   'eol-squamata-1704',
                   'eol-testudines-52570439',
                   'eol-trochilidae-8021',
                   'eol-corvidae-7557',
                   'eol-turdidae-1603',
                   'eol-fringillidae-7548',
                   'eol-columbidae-7978',
                   'eol-mimidae-7535',
                   'eol-tyrannidae-1601',
                   'eol-picidae-1595',
                   'eol-strigidae-8660',
                   'eol-accipitridae-8016',
                   'eol-cathartidae-2922049',
                   'eol-charadriidae-8011',
                   'eol-phasianidae-7591',
                   'eol-anatidae-8027',
                   'eol-phrynosomatidae-8105',
                   'eol-anguidae-1731',
                   'eol-scincidae-8109',
                   'eol-colubridae-1722',
                   'eol-viperidae-8116',
                   'eol-emydidae-8127',
                   'eol-calypte-45509650',
                   'eol-aphelocoma-45509982',
                   'eol-turdus-45510214',
                   'eol-haemorhous-45510332',
                   'eol-zenaida-45509401',
                   'eol-mimus-45510148',
                   'eol-sayornis-45510885',
                   'eol-dryobates-4425423',
                   'eol-melanerpes-45509722',
                   'eol-nucifraga-45509997',
                   'eol-bubo-45510726',
                   'eol-buteo-45511418',
                   'eol-cathartes-45511375',
                   'eol-charadrius-45509154',
                   'eol-meleagris-45510618',
                   'eol-anas-45510553',
                   'eol-sceloporus-19576',
                   'eol-elgaria-35993',
                   'eol-plestiodon-35582',
                   'eol-pituophis-35537',
                   'eol-crotalus-15711',
                   'eol-contia-35661',
                   'eol-lampropeltis-17021',
                   'eol-thamnophis-32426',
                   'eol-trachemys-14535',
                   'eol-actinemys-2815685',
                   'eol-calypte-anna-45509651',
                   'animal-diversity-web-calypte-anna',
                   'audubon-annas-hummingbird',
                   'eol-aphelocoma-californica-45509986',
                   'animal-diversity-web-aphelocoma-californica',
                   'audubon-california-scrub-jay',
                   'eol-turdus-migratorius-45510233',
                   'animal-diversity-web-turdus-migratorius',
                   'audubon-american-robin',
                   'eol-haemorhous-mexicanus-45510335',
                   'animal-diversity-web-carpodacus-mexicanus',
                   'audubon-house-finch',
                   'birds-of-stanford-house-finch',
                   'eol-zenaida-macroura-45509402',
                   'animal-diversity-web-zenaida-macroura',
                   'audubon-mourning-dove',
                   'eol-mimus-polyglottos-45510149',
                   'animal-diversity-web-mimus-polyglottos',
                   'audubon-northern-mockingbird',
                   'eol-sayornis-nigricans-45510887',
                   'audubon-black-phoebe',
                   'birds-of-stanford-black-phoebe',
                   'american-bird-conservancy-black-phoebe',
                   'eol-dryobates-nuttallii-912560',
                   'audubon-nuttalls-woodpecker',
                   'birds-of-stanford-nuttalls-woodpecker',
                   'eol-melanerpes-formicivorus-45509727',
                   'animal-diversity-web-melanerpes-formicivorus-acorn-woodpecker',
                   'audubon-acorn-woodpecker',
                   'eol-nucifraga-columbiana-45509998',
                   'animal-diversity-web-nucifraga-columbiana-clarks-nutcracker',
                   'audubon-clarks-nutcracker',
                   'eol-bubo-virginianus-45510728',
                   'animal-diversity-web-bubo-virginianus-great-horned-owl',
                   'audubon-great-horned-owl',
                   'eol-buteo-jamaicensis-45511426',
                   'animal-diversity-web-buteo-jamaicensis-red-tailed-hawk',
                   'audubon-red-tailed-hawk',
                   'eol-cathartes-aura-45511376',
                   'animal-diversity-web-cathartes-aura-turkey-vulture',
                   'audubon-turkey-vulture',
                   'eol-charadrius-vociferus-45509159',
                   'animal-diversity-web-charadrius-vociferus-killdeer',
                   'audubon-killdeer',
                   'eol-meleagris-gallopavo-45510619',
                   'animal-diversity-web-meleagris-gallopavo-wild-turkey',
                   'audubon-wild-turkey',
                   'eol-anas-platyrhynchos-45510559',
                   'animal-diversity-web-anas-platyrhynchos-mallard',
                   'audubon-mallard',
                   'biokids-anas-platyrhynchos-mallard',
                   'pa-game-commission-mallard-ducks',
                   'eol-sceloporus-occidentalis-790717',
                   'californiaherps-great-basin-fence-lizard-sceloporus-occidentalis-longipes',
                   'uc-ipm-lizards',
                   'eol-elgaria-multicarinata-794874',
                   'californiaherps-southern-alligator-lizard-elgaria-multicarinata',
                   'city-of-san-diego-southern-california-wildlife-native-reptiles-rattlesnakes',
                   'pmc-functional-and-structural-diversification-of-the-anguimorpha-lizard-venom-system',
                   'eol-plestiodon-skiltonianus-47048070',
                   'californiaherps-northwestern-skink-plestiodon-skiltonianus-skiltonianus',
                   'missouri-conservation-a-guide-to-missouris-lizards',
                   'eol-pituophis-catenifer-47046707',
                   'animal-diversity-web-pituophis-catenifer-gopher-snake',
                   'cdfw-rattlesnake',
                   'californiaherps-pacific-gophersnake-pituophis-catenifer-catenifer',
                   'eol-crotalus-oreganus-289213',
                   'californiaherps-northern-pacific-rattlesnake-crotalus-oreganus-oreganus',
                   'california-poison-control-rattlesnakes',
                   'cdc-venomous-snakes-at-work',
                   'eol-contia-tenuis-454890',
                   'animal-diversity-web-contia-tenuis-sharptail-snake',
                   'californiaherps-common-sharp-tailed-snake-contia-tenuis',
                   'burke-museum-sharp-tailed-snake',
                   'eol-lampropeltis-californiae-1280648',
                   'californiaherps-california-kingsnake-lampropeltis-californiae',
                   'colorado-parks-and-wildlife-california-kingsnake',
                   'la-zoo-california-kingsnake',
                   'msd-manual-snakebites',
                   'eol-thamnophis-sirtalis-1055202',
                   'californiaherps-california-red-sided-gartersnake-thamnophis-sirtalis-infernalis',
                   'tennessee-poison-center-are-garter-snakes-venomous',
                   'animal-diversity-web-thamnophis-sirtalis-common-garter-snake',
                   'bc-environment-sharp-tailed-snake-identification-guide',
                   'eol-trachemys-scripta-52570494',
                   'animal-diversity-web-trachemys-scripta-pond-slider',
                   'californiaherps-red-eared-slider-trachemys-scripta-elegans',
                   'turtle-conservation-society-are-there-any-poisonous-turtles',
                   'eol-actinemys-marmorata-52231874',
                   'californiaherps-northwestern-pond-turtle-actinemys-marmorata',
                   'national-park-service-northwestern-pond-turtle',
                   'biokids-viperidae-vipers',
                   'pmc-managing-snakebite',
                   'doi-energetics-lifestyle-and-reproduction-in-birds');
    IF existing IS NOT NULL THEN
        RAISE EXCEPTION 'Refusing to add the vertebrates: citation(s) % already exist. Nothing was changed.', existing;
    END IF;

    -- ── Rank chain ────────────────────────────────────────────────────────────────────────────
    CREATE TABLE vertebrate_order (
        id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
        name                   VARCHAR(64)  NOT NULL UNIQUE,
        vertebrate_group       VARCHAR(16)  NOT NULL,             -- VertebrateGroup enum name: the order decides it
        taxonomic_order        VARCHAR(128) NOT NULL,
        placed_in              VARCHAR(64),                       -- clade name, no FK
        description_preschool  TEXT NOT NULL,
        description_elementary TEXT NOT NULL,
        description_secondary  TEXT NOT NULL,
        description_university  TEXT NOT NULL,
        eol_page_id            VARCHAR(18)  -- the rank's EOL page id, no FK
    );
    CREATE UNIQUE INDEX vertebrate_order_eol_page_id_uq ON vertebrate_order (eol_page_id);
    CREATE TABLE vertebrate_order_common_name (
        order_id BIGINT       NOT NULL REFERENCES vertebrate_order(id),
        label    VARCHAR(128) NOT NULL,
        locale   VARCHAR(35)  NOT NULL,
        PRIMARY KEY (order_id, label, locale)
    );

    CREATE TABLE vertebrate_family (
        id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
        name                   VARCHAR(64)  NOT NULL UNIQUE,
        order_id               BIGINT       NOT NULL REFERENCES vertebrate_order(id),
        taxonomic_family       VARCHAR(128) NOT NULL,
        placed_in              VARCHAR(64),                       -- clade name, no FK
        description_preschool  TEXT NOT NULL,
        description_elementary TEXT NOT NULL,
        description_secondary  TEXT NOT NULL,
        description_university  TEXT NOT NULL,
        eol_page_id            VARCHAR(18)  -- the rank's EOL page id, no FK
    );
    CREATE UNIQUE INDEX vertebrate_family_eol_page_id_uq ON vertebrate_family (eol_page_id);
    CREATE TABLE vertebrate_family_common_name (
        family_id BIGINT       NOT NULL REFERENCES vertebrate_family(id),
        label     VARCHAR(128) NOT NULL,
        locale    VARCHAR(35)  NOT NULL,
        PRIMARY KEY (family_id, label, locale)
    );

    CREATE TABLE vertebrate_genus (
        id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
        name                   VARCHAR(64)  NOT NULL UNIQUE,
        family_id              BIGINT       NOT NULL REFERENCES vertebrate_family(id),
        taxonomic_family       VARCHAR(128) NOT NULL,
        taxonomic_genus        VARCHAR(128) NOT NULL,
        description_preschool  TEXT NOT NULL,
        description_elementary TEXT NOT NULL,
        description_secondary  TEXT NOT NULL,
        description_university  TEXT NOT NULL,
        eol_page_id            VARCHAR(18)  -- the rank's EOL page id, no FK
    );
    CREATE UNIQUE INDEX vertebrate_genus_eol_page_id_uq ON vertebrate_genus (eol_page_id);
    CREATE TABLE vertebrate_genus_common_name (
        genus_id BIGINT       NOT NULL REFERENCES vertebrate_genus(id),
        label    VARCHAR(128) NOT NULL,
        locale   VARCHAR(35)  NOT NULL,
        PRIMARY KEY (genus_id, label, locale)
    );

    CREATE TABLE vertebrate_species (
        id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
        name                   VARCHAR(64)  NOT NULL UNIQUE,
        genus_id               BIGINT       NOT NULL REFERENCES vertebrate_genus(id),
        epithet                VARCHAR(128) NOT NULL,
        description_preschool  TEXT NOT NULL,
        description_elementary TEXT NOT NULL,
        description_secondary  TEXT NOT NULL,
        description_university  TEXT NOT NULL,
        eol_page_id            VARCHAR(18)  -- the rank's EOL page id, no FK
    );
    CREATE UNIQUE INDEX vertebrate_species_eol_page_id_uq ON vertebrate_species (eol_page_id);
    CREATE TABLE vertebrate_species_common_name (
        species_id BIGINT       NOT NULL REFERENCES vertebrate_species(id),
        label      VARCHAR(128) NOT NULL,
        locale     VARCHAR(35)  NOT NULL,
        PRIMARY KEY (species_id, label, locale)
    );

    -- ── Facts, each about one rank ─────────────────────────────────────────────────────────────
    CREATE TABLE vertebrate_diet (
        id           UUID PRIMARY KEY,
        subject_rank VARCHAR(16)   NOT NULL,                      -- ORDER|FAMILY|GENUS|SPECIES
        subject      VARCHAR(64)   NOT NULL,                      -- polymorphic rank ref, no FK
        UNIQUE (subject_rank, subject)
    );
    CREATE TABLE vertebrate_diet_food (
        diet_id UUID        NOT NULL REFERENCES vertebrate_diet(id),
        food    VARCHAR(32) NOT NULL,                             -- VertebrateFood enum name
        PRIMARY KEY (diet_id, food)
    );
    CREATE TABLE vertebrate_activity (
        id           UUID PRIMARY KEY,
        subject_rank VARCHAR(16)   NOT NULL,                      -- ORDER|FAMILY|GENUS|SPECIES
        subject      VARCHAR(64)   NOT NULL,                      -- polymorphic rank ref, no FK
        UNIQUE (subject_rank, subject)
    );
    CREATE TABLE vertebrate_activity_time (
        activity_id UUID        NOT NULL REFERENCES vertebrate_activity(id),
        time_of_day VARCHAR(16) NOT NULL,                         -- ActivityTime enum name
        PRIMARY KEY (activity_id, time_of_day)
    );
    CREATE TABLE bird_nesting (
        id           UUID PRIMARY KEY,
        subject_rank VARCHAR(16)   NOT NULL,                      -- ORDER|FAMILY|GENUS|SPECIES
        subject      VARCHAR(64)   NOT NULL,                      -- polymorphic rank ref, no FK
        nest         VARCHAR(32),                                 -- NestType enum name
        chicks       VARCHAR(32),                                 -- ChickDevelopment enum name
        UNIQUE (subject_rank, subject),
        CONSTRAINT bird_nesting_something_recorded CHECK (nest IS NOT NULL OR chicks IS NOT NULL)
    );
    CREATE TABLE reptile_venom (
        id           UUID PRIMARY KEY,
        subject_rank VARCHAR(16)   NOT NULL,                      -- ORDER|FAMILY|GENUS|SPECIES
        subject      VARCHAR(64)   NOT NULL,                      -- polymorphic rank ref, no FK
        status       VARCHAR(16)   NOT NULL,                      -- VenomStatus enum name
        advice       VARCHAR(1000),
        UNIQUE (subject_rank, subject),
        CONSTRAINT reptile_venom_advice_when_dangerous CHECK (status <> 'DANGEROUS' OR advice IS NOT NULL)
    );
    CREATE TABLE reptile_birth (
        id           UUID PRIMARY KEY,
        subject_rank VARCHAR(16)   NOT NULL,                      -- ORDER|FAMILY|GENUS|SPECIES
        subject      VARCHAR(64)   NOT NULL,                      -- polymorphic rank ref, no FK
        mode         VARCHAR(16)   NOT NULL,                      -- BirthMode enum name
        UNIQUE (subject_rank, subject)
    );

    -- ── Cross-domain catalog search: token view + trigram indexes ──────────────────────────────
    CREATE VIEW vertebrate_catalog_token AS
          SELECT o.name AS token, o.name AS slug, true  AS is_slug, 'vertebrates' AS domain, 'vertebrate-order'   AS entity_type FROM vertebrate_order o
    UNION ALL SELECT o.taxonomic_order, o.name, false, 'vertebrates', 'vertebrate-order'   FROM vertebrate_order o
    UNION ALL SELECT cn.label, o.name, false, 'vertebrates', 'vertebrate-order'   FROM vertebrate_order_common_name  cn JOIN vertebrate_order  o ON cn.order_id  = o.id
    UNION ALL SELECT f.name, f.name, true,  'vertebrates', 'vertebrate-family'  FROM vertebrate_family f
    UNION ALL SELECT f.taxonomic_family, f.name, false, 'vertebrates', 'vertebrate-family'  FROM vertebrate_family f
    UNION ALL SELECT cn.label, f.name, false, 'vertebrates', 'vertebrate-family'  FROM vertebrate_family_common_name cn JOIN vertebrate_family f ON cn.family_id = f.id
    UNION ALL SELECT g.name, g.name, true,  'vertebrates', 'vertebrate-genus'   FROM vertebrate_genus g
    UNION ALL SELECT g.taxonomic_genus, g.name, false, 'vertebrates', 'vertebrate-genus'   FROM vertebrate_genus g
    UNION ALL SELECT cn.label, g.name, false, 'vertebrates', 'vertebrate-genus'   FROM vertebrate_genus_common_name  cn JOIN vertebrate_genus  g ON cn.genus_id  = g.id
    UNION ALL SELECT s.name, s.name, true,  'vertebrates', 'vertebrate-species' FROM vertebrate_species s
    UNION ALL SELECT s.epithet, s.name, false, 'vertebrates', 'vertebrate-species' FROM vertebrate_species s
    UNION ALL SELECT (g.taxonomic_genus || ' ' || s.epithet)::varchar, s.name, false, 'vertebrates', 'vertebrate-species' FROM vertebrate_species s JOIN vertebrate_genus g ON s.genus_id = g.id
    UNION ALL SELECT (left(g.taxonomic_genus, 1) || '. ' || s.epithet)::varchar, s.name, false, 'vertebrates', 'vertebrate-species' FROM vertebrate_species s JOIN vertebrate_genus g ON s.genus_id = g.id
    UNION ALL SELECT cn.label, s.name, false, 'vertebrates', 'vertebrate-species' FROM vertebrate_species_common_name cn JOIN vertebrate_species s ON cn.species_id = s.id;

    -- Operator class is schema-qualified (public.gin_trgm_ops) rather than relying on search_path:
    -- the schema-drift IT applies this DDL with search_path restricted to an isolated scratch
    -- schema, and pg_trgm (installed once, database-wide) lives in "public".
    CREATE INDEX vertebrate_order_name_trgm   ON vertebrate_order   USING gin (lower(name) public.gin_trgm_ops);
    CREATE INDEX vertebrate_family_name_trgm  ON vertebrate_family  USING gin (lower(name) public.gin_trgm_ops);
    CREATE INDEX vertebrate_genus_name_trgm   ON vertebrate_genus   USING gin (lower(name) public.gin_trgm_ops);
    CREATE INDEX vertebrate_species_name_trgm ON vertebrate_species USING gin (lower(name) public.gin_trgm_ops);
    CREATE INDEX vertebrate_species_cn_trgm   ON vertebrate_species_common_name USING gin (lower(label) public.gin_trgm_ops);
    -- The token view also searches each rank's scientific name, the species epithet, and every rank's
    -- common-name labels, so those columns need their own trigram indexes too (search matches
    -- `lower(token) LIKE '%q%'`, so each index is on `lower(<col>)`).
    CREATE INDEX vertebrate_order_taxo_trgm    ON vertebrate_order   USING gin (lower(taxonomic_order)  public.gin_trgm_ops);
    CREATE INDEX vertebrate_family_taxo_trgm   ON vertebrate_family  USING gin (lower(taxonomic_family) public.gin_trgm_ops);
    CREATE INDEX vertebrate_genus_taxo_trgm    ON vertebrate_genus   USING gin (lower(taxonomic_genus)  public.gin_trgm_ops);
    CREATE INDEX vertebrate_species_epithet_trgm ON vertebrate_species USING gin (lower(epithet)        public.gin_trgm_ops);
    CREATE INDEX vertebrate_order_cn_trgm      ON vertebrate_order_common_name  USING gin (lower(label) public.gin_trgm_ops);
    CREATE INDEX vertebrate_family_cn_trgm     ON vertebrate_family_common_name USING gin (lower(label) public.gin_trgm_ops);
    CREATE INDEX vertebrate_genus_cn_trgm      ON vertebrate_genus_common_name  USING gin (lower(label) public.gin_trgm_ops);

    INSERT INTO vertebrate_order (name, vertebrate_group, taxonomic_order, placed_in, description_preschool, description_elementary, description_secondary, description_university, eol_page_id)
    VALUES
           ('apodiformes', 'BIRD', 'Apodiformes', 'aves', 'Hummingbirds and swifts are super fliers. Hummingbirds can stop in the air like a tiny helicopter. Their feet are very small, because they would much rather fly than walk!', 'Apodiformes holds the hummingbirds and the swifts. The name means "without feet". They do have feet, but very small ones, good for perching or clinging and no use for walking. Swifts chase insects high in the sky. Hummingbirds hover at flowers to drink nectar.', 'Apodiformes brings together hummingbirds (Trochilidae), swifts (Apodidae) and treeswifts. They share a short upper arm bone and long hand bones, which put most of the wing''s power in the outer wing. Hummingbirds can turn the wing over on the backstroke and get lift in both directions, which is how they hover.', 'Apodiformes in the traditional sense holds Apodidae, Hemiprocnidae and Trochilidae. Molecular work nests this group inside the nightbirds, so some classifications widen the order or use Caprimulgiformes for all of them. Nocturnal ancestry on that reading means the day-active habit of swifts and hummingbirds is derived.', '8020'),
           ('passeriformes', 'BIRD', 'Passeriformes', 'aves', 'Robins, jays, finches and sparrows are perching birds. They have three toes in front and one behind, so they can hold tight to a twig, even when they are asleep.', 'Passeriformes is the biggest group of birds: more than half of all the kinds of birds in the world. Their feet are made for perching, with three toes forward and one strong toe back. Many of them sing. Their chicks hatch blind and nearly naked, and the parents bring food to the nest.', 'Passeriformes, the perching birds, holds about six thousand species. The foot is anisodactyl (three toes forward, one back), and a tendon arrangement tightens the grip as the leg bends. Most members are songbirds (oscines), which learn songs and make them with a complex voice box, the syrinx. Flycatchers belong to the other large branch, the suboscines, whose songs are mostly inborn.', 'Passeriformes divides into Acanthisitti (New Zealand wrens), Tyranni (suboscines) and Passeri (oscines). The oscines have their deepest branches in Australasia, which points to an origin there and a later spread across the world. Syringeal muscles and the forebrain nuclei for learned song separate the oscines from most suboscines. Family limits have moved often as sequence data replaced older groupings based on bill shape.', '1596'),
           ('columbiformes', 'BIRD', 'Columbiformes', 'aves', 'Pigeons and doves are plump birds with small heads. They say "coo". The mummy and the daddy both make a special milk in their throats to feed their babies!', 'Columbiformes is the order of pigeons and doves. They have round bodies, small heads and short legs, and most eat seeds or fruit. Both parents feed the chicks on "crop milk", a rich food made in the throat pouch. Pigeons can suck up water without tipping the head back, which most birds cannot do.', 'Columbiformes holds one living family, Columbidae, with over three hundred species. Both sexes produce crop milk, shed from the lining of the crop, which lets the pair raise young on a diet of seeds without needing many insects. Clutches are small, usually one or two eggs. The dodo was a giant flightless member of this order.', 'Columbiformes contains Columbidae, with the extinct dodo and Rodrigues solitaire nested inside it near the Nicobar pigeon. Genomic studies place the order near sandgrouse and mesites. Crop milk secretion is under prolactin control in both sexes, a parallel to mammalian lactation that arose on its own.', '7976'),
           ('piciformes', 'BIRD', 'Piciformes', 'aves', 'Tap, tap, tap! Woodpeckers knock on trees with their strong beaks. They are looking for bugs, making a home, or sending a message.', 'Piciformes holds the woodpeckers and their relatives, such as the toucans. Most have two toes pointing forward and two pointing back, which helps woodpeckers climb a trunk. They nest in holes, and other animals often move in when the hole is empty.', 'Piciformes includes woodpeckers, honeyguides, toucans, barbets and, in many lists, puffbirds and jacamars. Most have zygodactyl feet, two toes forward and two back. They nest in cavities and lay white eggs. By digging fresh holes, woodpeckers supply homes for owls, bluebirds, swallows and squirrels that cannot dig their own.', 'Piciformes comprises Pici (woodpeckers, honeyguides and the barbet and toucan lineages) and, by most treatments, Galbuli (jacamars and puffbirds). Zygodactyly and features of the flexor tendons unite the group. The toucans arose within the barbets, which is why the old barbet family has been split.', '1592'),
           ('strigiformes', 'BIRD', 'Strigiformes', 'aves', 'Owls have big round eyes and very quiet wings. Many of them wake up when you go to bed. An owl can turn its head so far that it looks behind itself!', 'Strigiformes is the order of owls. Most owls hunt at night or at dusk. Soft edges on their feathers make their flight almost silent. Their eyes are too big to roll around, so an owl turns its whole head to look about. Owls swallow small animals whole and later cough up a pellet of fur and bones.', 'Strigiformes has two families: the barn owls (Tytonidae) and the typical owls (Strigidae). The face is a dish of stiff feathers that gathers sound, and in some species one ear opening sits higher than the other, which helps the owl find a mouse it cannot see. Fringed wing feathers quiet the air. The outer toe can swing backward for a firmer grip.', 'Strigiformes is monophyletic, with Tytonidae and Strigidae as its living families. Its place within the landbirds is hard to resolve; genomic trees put it near the hawks or near the mousebird and woodpecker lineage. Resemblance to falcons and hawks in talon and bill reflects a shared way of hunting as much as shared ancestry.', '696'),
           ('accipitriformes', 'BIRD', 'Accipitriformes', 'aves', 'Hawks and eagles have sharp eyes, hooked beaks and strong feet with claws. They glide round and round in the sky, looking down for something to eat.', 'Accipitriformes holds hawks, eagles, kites, the osprey and vultures. They are active by day and have very sharp eyesight and hooked beaks. Hawks and eagles catch prey with their feet. Vultures eat animals that have already died, which keeps the land clean.', 'Accipitriformes covers most of the day-flying birds of prey. Falcons look like them, but DNA shows that falcons are closer to parrots and songbirds, so they have an order of their own. In many species the female is larger than the male. The New World vultures are often placed here, and some lists give them their own order, Cathartiformes.', 'Accipitriformes includes Accipitridae, Pandionidae, Sagittariidae and, in this catalogue, Cathartidae, following EOL''s tree. Several world lists separate the last as Cathartiformes; the two treatments agree that they are close relatives. The likeness of falcons (Falconiformes) is convergent. Soaring members share broad, slotted wings suited to thermals.', '2942901'),
           ('charadriiformes', 'BIRD', 'Charadriiformes', 'aves', 'These birds love the water''s edge. Some run along the sand on quick little legs. Gulls belong to this family too!', 'Charadriiformes is the order of shorebirds, gulls, terns and puffins. Many live beside the sea, lakes or rivers, and some, like the killdeer, live happily in fields. Lots of them nest on the ground, with speckled eggs that look like pebbles.', 'Charadriiformes holds nearly four hundred species in three broad branches: the plovers and their allies, the sandpipers and their allies, and the gulls, terns and auks. Bill shapes differ widely, which lets several species feed side by side on one mudflat at different depths. Many make long migrations between the Arctic and the south.', 'Charadriiformes resolves into the suborders Charadrii, Scolopaci and Lari. Ground nesting, cryptic eggs and precocial or semi-precocial young are widespread, and distraction displays recur in several families. Mating systems vary unusually, with polyandry and male-only care evolving more than once, which has made the order a model group for the study of parental care.', '2917972'),
           ('galliformes', 'BIRD', 'Galliformes', 'aves', 'Chickens, turkeys and quail all belong together. They walk and scratch in the dirt to find their dinner. They can fly, but mostly they walk.', 'Galliformes holds the turkeys, quail, pheasants, grouse and the farm chicken. They have heavy bodies, strong legs and short round wings. They scratch the ground to find seeds and insects. Their chicks hatch covered in down and can soon follow their mother.', 'Galliformes are the landfowl: heavy, mostly ground-feeding birds with a strong gizzard that grinds seeds. Short, rounded wings give a fast burst of flight to escape, but not long journeys. Males of many species are brightly coloured, with displays, spurs or wattles. Chicks are precocial and feed themselves soon after hatching.', 'Galliformes is sister to Anseriformes, and together they form Galloanserae, one of the two branches of Neognathae. It includes Megapodiidae, Cracidae, Numididae, Odontophoridae and Phasianidae. Strong sexual selection in the pheasant family, with its leks, trains and spurs, contrasts with the monogamy and modest dress of the New World quail.', '7589'),
           ('anseriformes', 'BIRD', 'Anseriformes', 'aves', 'Ducks, geese and swans have wide feet like paddles. Water rolls right off their feathers, so they stay warm and dry when they swim.', 'Anseriformes is the order of ducks, geese and swans. Webbed feet push them through the water. They spread oil over their feathers with their beaks to keep the water out. Ducklings and goslings hatch covered in down, and they can walk and swim very soon.', 'Anseriformes holds the ducks, geese and swans (Anatidae) with the magpie goose and the South American screamers. Most have a broad bill edged with small plates that strain food from water and mud. Many lose all their flight feathers at once in a yearly moult and cannot fly for a few weeks. Young are precocial.', 'Anseriformes comprises Anhimidae, Anseranatidae and Anatidae and is sister to Galliformes in Galloanserae. The late Cretaceous fossil Vegavis has been placed on or near this branch, which would make it evidence that crown birds had diversified before the end of the Cretaceous, although that placement is debated.', '8024'),
           ('squamata', 'REPTILE', 'Squamata', 'reptilia', 'Lizards and snakes are cousins. They all have scaly skin, and they peel it off when they grow, like taking off a tight sock!', 'Squamata is the order of lizards and snakes. Their skin is covered in scales, and they shed the outer layer as they grow. They smell by flicking out the tongue. Most lay eggs, and some give birth to live babies. They warm up in the sun and cool down in the shade.', 'Squamata is the largest order of reptiles, with over eleven thousand species. Its members shed the skin, sense chemicals with the vomeronasal organ in the roof of the mouth, and have a loosely hinged upper jaw. Live birth has evolved from egg laying many separate times. Snakes arose within the lizards, so some lizards are closer to snakes than to other lizards.', 'Squamata is sister to Rhynchocephalia, whose one survivor is the tuatara, within Lepidosauria. Molecular trees put geckos and their allies near the base and unite snakes, iguanians and anguimorphs as Toxicofera, in conflict with trees from anatomy that split Iguania from all the rest. Viviparity has arisen on the order of a hundred times here, more often than in all other vertebrates together.', '1704'),
           ('testudines', 'REPTILE', 'Testudines', 'reptilia', 'A turtle carries its house on its back. It can never climb out, because the shell is part of its body!', 'Testudines is the order of turtles and tortoises. The shell is made of bone, joined to the turtle''s ribs and backbone and covered with hard plates. Turtles have beaks and no teeth. All of them lay their eggs on land, even the ones that live in the sea. Many live for a very long time.', 'Testudines holds more than three hundred species. The upper shell (carapace) includes the ribs and backbone, and the lower shell (plastron) includes the collarbones. Hidden-necked turtles pull the head straight back, and side-necked turtles fold the neck sideways. In many species the temperature of the nest decides whether an egg becomes a male or a female.', 'Testudines divides into Cryptodira and Pleurodira. Fossils such as Eunotosaurus, Pappochelys and Odontochelys trace the shell from broadened ribs and a plastron to a full carapace. The skull has no temporal openings, yet molecular data firmly place turtles beside archosaurs, so the closed skull is a secondary state. Many species are threatened by habitat loss and collection.', '52570439');

    INSERT INTO vertebrate_order_common_name (order_id, label, locale)
    SELECT p.id, v.label, v.locale
    FROM (VALUES
           ('apodiformes', 'hummingbirds and swifts', 'en'),
           ('passeriformes', 'perching birds', 'en'),
           ('passeriformes', 'songbirds', 'en'),
           ('columbiformes', 'pigeons and doves', 'en'),
           ('piciformes', 'woodpeckers and their relatives', 'en'),
           ('strigiformes', 'owls', 'en'),
           ('accipitriformes', 'hawks, eagles and vultures', 'en'),
           ('charadriiformes', 'shorebirds, gulls and their relatives', 'en'),
           ('galliformes', 'landfowl', 'en'),
           ('anseriformes', 'waterfowl', 'en'),
           ('squamata', 'lizards and snakes', 'en'),
           ('testudines', 'turtles and tortoises', 'en')
         ) AS v (name, label, locale)
    JOIN vertebrate_order p ON p.name = v.name;

    INSERT INTO vertebrate_family (name, order_id, taxonomic_family, placed_in, description_preschool, description_elementary, description_secondary, description_university, eol_page_id)
    SELECT v.name, p.id, v.taxonomic_family, v.placed_in, v.description_preschool, v.description_elementary, v.description_secondary, v.description_university, v.eol_page_id
    FROM (VALUES
           ('trochilidae', 'apodiformes', 'Trochilidae', NULL, 'Hummingbirds are the tiniest birds. Their wings beat so fast that you hear a hum. They sip sweet nectar from flowers with a long, thin tongue.', 'Trochilidae is the hummingbird family. Hummingbirds live only in the Americas. They can hover, and they can even fly backward. They drink nectar for energy and catch tiny insects for protein. Their throats flash with colour when the light hits them.', 'Trochilidae holds over three hundred species, all in the Americas. Hovering costs a great deal of energy, so they feed often and may cool down into torpor at night to save fuel. The bright throat colours come from structure in the feathers, not pigment, and so they change with the angle of the light. As they feed they carry pollen from flower to flower.', 'Trochilidae shows convergence with sunbirds and other nectar feeders in bill and tongue, though the hummingbird tongue traps fluid by opening and closing along its length. Metabolic rates in hovering flight are among the highest measured in vertebrates. Bill shapes and flower shapes have shaped one another in many lineages.', '8021'),
           ('corvidae', 'passeriformes', 'Corvidae', NULL, 'Jays, crows and ravens are very clever birds. They hide food and remember where they put it. They can be noisy too!', 'Corvidae is the family of crows, ravens, jays, magpies and nutcrackers. They are some of the cleverest birds. Many hide acorns or seeds to eat later. The ones they forget can grow into new trees, so jays help to plant forests.', 'Corvidae holds about 130 species found almost worldwide. They eat many kinds of food, and many store it. Experiments show strong memory for hiding places, and some species use tools. Many live in family groups. West Nile virus, which arrived in North America in 1999, killed large numbers of crows, jays and magpies.', 'Corvidae is an oscine family near the shrikes. Work on scrub-jays and nutcrackers has made it central to research on spatial memory and on planning in animals, including the finding that scrub-jays track what they stored, where and how long ago. Forebrain size relative to body size is high, comparable to that of parrots.', '7557'),
           ('turdidae', 'passeriformes', 'Turdidae', NULL, 'Thrushes hop on the grass and stop to look for worms. Many of them sing beautiful songs in the morning.', 'Turdidae is the thrush family. It holds the American robin and the bluebirds. Most eat insects and worms in spring and summer, and berries in autumn and winter. Many are fine singers.', 'Turdidae holds well over a hundred species of medium-sized songbirds. Young birds usually have spotted breasts, even where the adults do not. By eating berries and dropping the seeds elsewhere, thrushes spread many shrubs. Some species migrate long distances at night.', 'Turdidae in its current sense is narrower than it once was: many small chat-like birds were moved to the Old World flycatchers (Muscicapidae) on molecular evidence. The genus Turdus is one of the most widespread among songbirds and shows repeated dispersal across oceans.', '1603'),
           ('fringillidae', 'passeriformes', 'Fringillidae', NULL, 'Finches have short, strong beaks for cracking open seeds. Crunch! Many of them are red or yellow.', 'Fringillidae is the finch family. Finches have thick, cone-shaped beaks that crack seeds. Most eat seeds for much of the year, and many visit garden feeders. Many males have red or yellow feathers.', 'Fringillidae holds more than two hundred species, among them goldfinches, crossbills and the Hawaiian honeycreepers. The red and yellow colours of many finches come from carotenoids in food, so how bright a male is can depend on what he ate. Some species wander far in winters when seed crops fail.', 'Fringillidae includes the Hawaiian honeycreepers, a radiation from one finch-like colonist into forms with sickle, parrot and warbler bills. Darwin''s finches are not members: they belong with the tanagers. Carotenoid colouring has made the family a study system for honest signals and mate choice.', '7548'),
           ('columbidae', 'columbiformes', 'Columbidae', NULL, 'Doves and pigeons walk along bobbing their heads. When they fly up, their wings can clap or whistle.', 'Columbidae is the family of pigeons and doves. There is no strict difference: we tend to call the small ones doves and the big ones pigeons. They eat seeds and fruit and build thin, loose nests of twigs. Both parents make crop milk for the chicks.', 'Columbidae holds over three hundred species. Many swallow seeds whole and grind them in the gizzard with the help of grit. The passenger pigeon, once among the most abundant birds in North America, was hunted to extinction; the last one died in 1914. The rock pigeon has lived beside people for thousands of years.', 'Columbidae is the only living family of its order. Fruit doves of the Indo-Pacific form one of its largest radiations and are major seed dispersers on islands. Homing in domestic pigeons has been used to study sun-compass, magnetic and odour cues. Selective breeding of the rock pigeon gave Darwin his opening example in On the Origin of Species.', '7978'),
           ('mimidae', 'passeriformes', 'Mimidae', NULL, 'Mockingbirds are copycats! They listen to other birds and sing their songs back again.', 'Mimidae is the family of mockingbirds, thrashers and catbirds. They live only in the Americas. Many copy the songs of other birds. They have long tails, and thrashers have long curved beaks for digging in fallen leaves.', 'Mimidae holds about thirty-five species. Many learn sounds throughout life and string them into long songs. Larger song collections may help a male win a mate or hold a territory. Mockingbirds on the Galápagos differ from island to island, and Darwin noticed this before he understood the finches.', 'Mimidae is sister to the starlings (Sturnidae), another family of mimics. Vocal copying is prominent in Mimus and weaker in Toxostoma. The Galápagos mockingbirds, once placed in Nesomimus, nest within Mimus and record a colonisation from the mainland.', '7535'),
           ('tyrannidae', 'passeriformes', 'Tyrannidae', NULL, 'Flycatchers sit very still, then zoom out to catch a fly and come straight back to their perch. Snap!', 'Tyrannidae is the family of tyrant flycatchers. A flycatcher waits on a perch, darts out to snatch an insect from the air, and often returns to the same spot. Many look alike, so people tell them apart by their calls.', 'Tyrannidae is one of the largest bird families, with around four hundred species, all in the Americas. Most take insects on the wing in short flights from a perch, called hawking or sallying. Stiff bristles grow around the bill of many species. Songs are mostly inborn, not learned.', 'Tyrannidae belongs to the suboscines (Tyranni). Its greatest variety is in South America, where members fill niches held by warblers, shrikes and pipits elsewhere. Family limits are disputed, and some authors raise several of its lineages to family rank. Cryptic species told apart by voice are frequent, as in Empidonax.', '1601'),
           ('picidae', 'piciformes', 'Picidae', NULL, 'A woodpecker''s beak is like a little hammer. Its tail props it up while it works, like the leg of a stool.', 'Picidae is the woodpecker family. Woodpeckers climb trunks with strong claws and lean on their stiff tail feathers. They drill to find insects, to make nest holes, and to drum messages. The tongue is very long and often sticky or barbed, for pulling insects out of cracks.', 'Picidae holds more than two hundred species. The tongue is supported by long bones and muscle that wrap around the back of the skull. A strong neck, a chisel-shaped bill and a skull that fits closely around the brain go with a life of pecking. Old nest holes are used by many animals, so woodpeckers shape the life of a whole wood.', 'Picidae includes the true woodpeckers, the piculets and the wrynecks. The hyoid apparatus is greatly extended and in some species reaches the nostril. The once popular idea that the skull works as a shock absorber has been challenged by measurements showing a stiff head, which suits efficient hammering; small brain size limits the danger.', '1595'),
           ('strigidae', 'strigiformes', 'Strigidae', NULL, 'Hoo, hoo! Owls have round faces that help them hear. They can hear a mouse moving in the grass in the dark.', 'Strigidae is the family of typical owls. It holds nearly every owl except the barn owls. They range from owls the size of a sparrow to great big ones. Some have tufts of feathers on their heads that look like ears or horns. The real ears are hidden at the sides of the face.', 'Strigidae holds about two hundred species. The tufts on some heads are only feathers and may help with hiding or signalling. Most species hunt at night, though a few are active by day. Owls swallow prey whole and bring up pellets of bones and fur, which let scientists learn exactly what they have eaten.', 'Strigidae is sister to Tytonidae. The genera Strix, Bubo and Asio hold many of the familiar large owls, and molecular work placed the snowy owl inside Bubo. Ear asymmetry has arisen several times within the family. Pellets give a record of small mammal communities that is used in ecology and in the study of cave deposits.', '8660'),
           ('accipitridae', 'accipitriformes', 'Accipitridae', NULL, 'Hawks and eagles can see much, much better than you can. They hold their food with big sharp claws called talons.', 'Accipitridae is the family of hawks, eagles, kites and the Old World vultures. They have hooked beaks and strong talons. Most catch live prey with their feet. Some soar in circles on warm rising air, and others dash through the trees.', 'Accipitridae holds about 250 species on every continent except Antarctica. Wing shape goes with the way of life: broad wings for soaring over open land, short rounded wings and a long tail for chasing through woods. Many species suffered when the pesticide DDT thinned their eggshells, and recovered after it was banned in many countries in the 1970s.', 'Accipitridae contains several lineages once kept apart by habit, such as two separate groups of Old World vultures. The genus Accipiter in its older sense is not monophyletic and has been divided. Reversed size dimorphism, with larger females, is strongest in species that hunt agile prey such as birds.', '8016'),
           ('cathartidae', 'accipitriformes', 'Cathartidae', NULL, 'Vultures are the clean-up crew. They eat animals that have already died. Their heads have no feathers, so they stay clean at dinner time!', 'Cathartidae is the family of New World vultures and condors. They live only in the Americas. They glide for hours with hardly a flap, looking for dead animals to eat. By cleaning up, they help stop germs from spreading.', 'Cathartidae holds seven living species, among them the turkey vulture and the California condor. Their feet are weak and suited to walking, not grabbing. Old World vultures look much like them, but the likeness comes from living the same way. The California condor fell to about two dozen birds in the 1980s and was brought back by breeding in captivity.', 'Cathartidae was once linked to storks, a view not supported by genomic data, which place it beside Accipitriformes. It is ranked as its own order, Cathartiformes, in several lists. Members of the genus Cathartes find carrion by smell with enlarged olfactory bulbs, a rare ability among birds of prey.', '2922049'),
           ('charadriidae', 'charadriiformes', 'Charadriidae', NULL, 'Plovers run, stop, look, and run again. Their babies look like little balls of fluff on legs.', 'Charadriidae is the family of plovers and lapwings. They have short beaks and big eyes. They feed by running a few steps, stopping to look, and pecking. Many lay their eggs on bare ground, where the eggs match the stones.', 'Charadriidae holds nearly seventy species. They hunt by sight, with a run, stop and peck pattern that differs from the probing of sandpipers. Nests are simple scrapes. Many adults lead predators away from eggs and chicks by pretending to have a broken wing. Beach-nesting species are easily disturbed by people and dogs.', 'Charadriidae includes the plovers and the lapwings (Vanellinae). Recent molecular work found the old genus Charadrius not to be monophyletic, and several lists now divide it. Distraction displays are well studied here and depend on nest stage and on the kind of predator.', '8011'),
           ('phasianidae', 'galliformes', 'Phasianidae', NULL, 'Turkeys and pheasants belong to this family. So does the chicken! The boys often have fancy feathers to show off.', 'Phasianidae is the family of pheasants, partridges, grouse, turkeys, peafowl and chickens. They feed mostly on the ground. Males are often larger and much more colourful, and they dance or strut for the females. All farm chickens come from the red junglefowl of Asia.', 'Phasianidae holds around 180 species. Many males have spurs on the legs, bright skin or long display feathers, and give no help with the young. Females are usually patterned to hide on the nest. The family has great importance for people through the chicken, the turkey and several game birds.', 'Phasianidae includes the grouse and turkeys, which were once given families of their own. Lekking in grouse and elaborate trains in peafowl make it a classic group for research on sexual selection. The domestic chicken descends mainly from Gallus gallus, and its genome was the first of any bird to be sequenced.', '7591'),
           ('anatidae', 'anseriformes', 'Anatidae', NULL, 'Quack! Ducks, geese and swans all swim. Some tip upside down to eat, with their tails in the air.', 'Anatidae is the family of ducks, geese and swans. They have webbed feet and flat beaks. Some ducks tip up to reach plants in shallow water, and others dive. Many fly long distances in flocks each spring and autumn.', 'Anatidae holds about 170 species. Dabbling ducks feed at the surface or by tipping up, diving ducks swim down, and geese graze on land. In many ducks the bright males lose their colours for a time after breeding, in what is called eclipse plumage. Large numbers spend the winter in wetlands and flooded fields.', 'Anatidae shows frequent hybridisation between species and even genera, which blurs species limits in groups such as the mallard complex. The usual division sets the whistling ducks apart from the geese and swans and from the true ducks. Filter-feeding plates (lamellae) vary in spacing with diet across the family.', '8027'),
           ('phrynosomatidae', 'squamata', 'Phrynosomatidae', 'reptilia', 'These lizards love the sun. Some do push-ups on a rock to say, "This is my spot!"', 'Phrynosomatidae is a family of North American lizards. It holds the fence lizards, the horned lizards and the side-blotched lizards. Many bask on rocks, logs and fences. Males often show coloured patches and bob up and down to warn other males.', 'Phrynosomatidae holds well over a hundred species, from Canada to Panama. Males use head bobs and push-ups, often with a flash of colour on the belly, to hold a territory. Horned lizards eat many ants and rely on hiding; some can squirt blood from the corners of their eyes at a predator.', 'Phrynosomatidae belongs to Pleurodonta within Iguania and is most varied in the deserts of the south-west and Mexico. Sceloporus, its largest genus, shows wide variation in chromosome number and includes many live-bearing species at high altitude. Uta stansburiana is known for a three-way mating strategy with frequency-dependent success.', '8105'),
           ('anguidae', 'squamata', 'Anguidae', 'reptilia', 'These lizards are long, with little legs or no legs at all. A lizard with no legs can look just like a snake!', 'Anguidae is a family of long-bodied lizards with hard scales. Alligator lizards have small legs. Glass lizards have none and are often taken for snakes, but they can blink, and snakes cannot. Many can drop their tails to escape.', 'Anguidae lizards carry small plates of bone, called osteoderms, under their scales, which makes the body stiff. A soft fold along each side lets the body stretch for breathing, food or eggs. Many species lose the tail when grabbed and grow a new one. Limbs have been reduced or lost more than once.', 'Anguidae falls within Anguimorpha, close to the lineage of beaded lizards and monitors. It includes Gerrhonotinae (alligator lizards), Anguinae (glass lizards and slow worms) and Diploglossinae, which some authors treat as a separate family. Repeated limb reduction makes it a useful group for studying the evolution of snake-like bodies.', '1731'),
           ('scincidae', 'squamata', 'Scincidae', 'reptilia', 'Skinks are smooth, shiny lizards. They wiggle through the leaves almost like little fish.', 'Scincidae is the skink family, one of the largest families of lizards. Skinks have smooth, glossy scales and short legs. Many hide under leaves, logs and stones. If something grabs a skink''s tail, the tail can break off and keep wriggling while the skink runs away.', 'Scincidae holds more than 1,600 species around the world. The smooth, overlapping scales are backed by bone. Many species can drop the tail, and in some the young have bright tails that may draw an attack away from the head. Some lay eggs and some bear live young. Legs have become smaller or vanished in many separate lines.', 'Scincidae is the richest family of lizards, with its greatest variety in Australia and south-east Asia. Independent transitions to limblessness and to live birth are numerous, including populations of single species that differ in birth mode. Some species, such as Tiliqua rugosa, form lasting pairs, and several Egernia live in family groups.', '8109'),
           ('colubridae', 'squamata', 'Colubridae', 'serpentes', 'This is a big family of snakes. Most are gentle, but some look like dangerous ones. We watch every snake from far away.', 'Colubridae is the largest family of snakes. It holds garter snakes, kingsnakes and gopher snakes. Most are not dangerous to people, but a few are. It is hard to be sure which snake you are seeing, so the rule is the same for all of them: stay back and leave it alone.', 'Colubridae holds well over half of the world''s snake species in the broad sense used here. Many have a gland behind the eye, Duvernoy''s gland, that makes a mild toxin, and in a few species, such as the African boomslang, the bite can kill a person. So belonging to this family does not show that a snake is harmless. Members eat almost every kind of prey.', 'Colubridae is used here broadly, as in EOL''s tree. Many recent authors raise its subfamilies (Natricinae, Dipsadinae and others) to families, which would move the garter snakes to Natricidae and the sharp-tailed snakes to Dipsadidae. Oral glands with toxic secretions are widespread among rear-fanged lineages, and the word "venomous" is applied to them unevenly in the literature.', '1722'),
           ('viperidae', 'squamata', 'Viperidae', 'serpentes', 'These snakes have venom, and their bite can hurt you very badly. If you see one, stop. Walk away slowly and tell a grown-up.', 'Viperidae is the family of vipers. It holds the rattlesnakes. Vipers have long, hollow fangs that fold back against the roof of the mouth and swing forward to bite. All of them are venomous, and a bite is an emergency. They would much rather hide than bite, so give them plenty of room.', 'Viperidae holds nearly four hundred species of venomous snakes. The long front fangs are hinged and work like hypodermic needles. Pit vipers, which include all the vipers of the Americas, have a heat-sensing pit on each side of the head that lets them aim at warm prey in the dark. Many bear live young.', 'Viperidae comprises Viperinae, Crotalinae and Azemiopinae. The rotating maxilla (solenoglyphy) permits long fangs in a short jaw. Crotaline facial pits detect infrared through TRPA1 channels in a thin, richly supplied membrane. Venom is a mixture of metalloproteinases, phospholipases and other proteins that varies between and within species, which matters for treating bites.', '8116'),
           ('emydidae', 'testudines', 'Emydidae', NULL, 'Pond turtles climb onto logs to lie in the sun. If you come too close, plop! They slide back into the water.', 'Emydidae is a family of pond, marsh and box turtles. Most live in fresh water and climb out on logs or banks to bask. Basking warms them and dries their shells. Females leave the water to dig nests and lay their eggs on land.', 'Emydidae holds around fifty species, nearly all in the Americas, with one line in Europe and its neighbours. Most are active by day and bask in groups. The food of some species shifts from mostly animals when young to more plants when grown. Nest temperature sets the sex of the young in many species.', 'Emydidae splits into Emydinae (pond, wood and box turtles) and Deirochelyinae (sliders, cooters, map and painted turtles). Hybrids occur among sliders where people have moved them. Trachemys scripta elegans, spread through the pet trade, is now found on most continents and is listed among the world''s worst invasive species.', '8127')
         ) AS v (name, parent, taxonomic_family, placed_in, description_preschool, description_elementary, description_secondary, description_university, eol_page_id)
    JOIN vertebrate_order p ON p.name = v.parent;

    INSERT INTO vertebrate_family_common_name (family_id, label, locale)
    SELECT p.id, v.label, v.locale
    FROM (VALUES
           ('trochilidae', 'hummingbirds', 'en'),
           ('corvidae', 'jays, crows and their relatives', 'en'),
           ('turdidae', 'thrushes', 'en'),
           ('fringillidae', 'true finches', 'en'),
           ('columbidae', 'pigeons and doves', 'en'),
           ('mimidae', 'mockingbirds and thrashers', 'en'),
           ('tyrannidae', 'tyrant flycatchers', 'en'),
           ('picidae', 'woodpeckers', 'en'),
           ('strigidae', 'typical owls', 'en'),
           ('accipitridae', 'hawks, eagles and kites', 'en'),
           ('cathartidae', 'New World vultures', 'en'),
           ('charadriidae', 'plovers and lapwings', 'en'),
           ('phasianidae', 'pheasants, grouse and turkeys', 'en'),
           ('anatidae', 'ducks, geese and swans', 'en'),
           ('phrynosomatidae', 'spiny lizards and their relatives', 'en'),
           ('anguidae', 'alligator lizards and glass lizards', 'en'),
           ('scincidae', 'skinks', 'en'),
           ('colubridae', 'colubrid snakes', 'en'),
           ('viperidae', 'vipers and pit vipers', 'en'),
           ('emydidae', 'pond and box turtles', 'en')
         ) AS v (name, label, locale)
    JOIN vertebrate_family p ON p.name = v.name;

    INSERT INTO vertebrate_genus (name, family_id, taxonomic_family, taxonomic_genus, description_preschool, description_elementary, description_secondary, description_university, eol_page_id)
    SELECT v.name, p.id, v.taxonomic_family, v.taxonomic_genus, v.description_preschool, v.description_elementary, v.description_secondary, v.description_university, v.eol_page_id
    FROM (VALUES
           ('calypte', 'trochilidae', 'Trochilidae', 'Calypte', 'These little hummingbirds have shiny throats that flash pink or purple in the sun.', 'Calypte is a small group of hummingbirds of western North America, with Anna''s and Costa''s hummingbirds. The males have bright colour on the crown as well as the throat, and long feathers at the sides of the throat.', 'Calypte holds two species. In both, the male''s iridescent colour covers the crown as well as the throat (the gorget). Males fly steep display dives and make a sharp sound at the bottom with their tail feathers.', 'Calypte belongs to the bee hummingbirds (Mellisugini). The two species, C. anna and C. costae, hybridise at times. Work on Calypte showed that the chirp of the display dive comes from fluttering of the outer tail feathers and not from the voice.', '45509650'),
           ('aphelocoma', 'corvidae', 'Corvidae', 'Aphelocoma', 'Scrub-jays are blue birds that love acorns. They hide them in the ground for later.', 'Aphelocoma is a group of jays with blue and grey feathers and no crest. They live in oak woods and scrub in North America and Mexico. They bury acorns one at a time and find many of them again.', 'Aphelocoma jays live among oaks and store acorns by the thousand, burying each one separately. Some species live as pairs, and others, such as the Florida scrub-jay, live in families where grown young help to raise the next brood.', 'Aphelocoma has been used widely to study cooperative breeding, because closely related species differ in it. The western scrub-jay was divided into California and Woodhouse''s scrub-jays in 2016 on differences in genes, plumage and bill shape that follow habitat.', '45509982'),
           ('turdus', 'turdidae', 'Turdidae', 'Turdus', 'These birds run across the grass, stop, and tip their heads. They are looking for worms!', 'Turdus is a large group of thrushes found on most continents. The American robin is one. They eat worms, insects and berries, and many build a strong cup nest with mud in it.', 'Turdus is one of the largest genera of songbirds. Its members feed on the ground, looking for worms and insects, and turn to fruit in the cold months. The European robin belongs to a different family; settlers gave the American bird its name for its red breast.', 'Turdus spread across the world by repeated flights over oceans and reached even remote islands. Its African, Eurasian and American groups do not form neat separate branches, a sign of several crossings.', '45510214'),
           ('haemorhous', 'fringillidae', 'Fringillidae', 'Haemorhous', 'These finches live in North America. The boys look as if they dipped their heads in red juice.', 'Haemorhous is a group of three North American finches: the house finch, the purple finch and Cassin''s finch. The males are red or rosy, and the females are brown and streaky.', 'Haemorhous holds three species that can be hard to tell apart. The red of the males comes from pigments in their food. They were once grouped with the rosefinches of Asia, but DNA showed that they are a separate line.', 'Haemorhous was split from Carpodacus when molecular work showed that the American species are not close to the Eurasian rosefinches. Carotenoid colour in H. mexicanus and its link to diet and health is a standard example in the study of honest signals.', '45510332'),
           ('zenaida', 'columbidae', 'Columbidae', 'Zenaida', 'These soft brown doves walk about picking up seeds. Coo, coo!', 'Zenaida is a group of American doves. They are brown or grey, with black spots on the wings. The mourning dove is the best known.', 'Zenaida holds seven species of medium-sized American doves that feed on the ground. The group was named after Princess Zénaïde Bonaparte, whose husband, Charles Lucien Bonaparte, studied birds.', 'Zenaida is an American genus closest to other New World ground-feeding pigeons. Z. macroura and Z. auriculata are close relatives that replace each other from north to south. The extinct passenger pigeon was once thought to be close to Zenaida; DNA places it nearer to the large Patagioenas pigeons.', '45509401'),
           ('mimus', 'mimidae', 'Mimidae', 'Mimus', 'These grey birds with long tails can sing lots and lots of different songs.', 'Mimus is a group of mockingbirds from North and South America and the Caribbean. They are mostly grey and white with long tails. Their scientific name means "mimic".', 'Mimus mockingbirds hold territories and defend them strongly, even against cats and people. Males add new sounds to their songs over the years. Four species live only on the Galápagos Islands.', 'Mimus now includes the Galápagos mockingbirds, whose differences between islands helped to lead Darwin to the idea that species change. Song collections in M. polyglottos can exceed a hundred types and can go on growing in adults.', '45510148'),
           ('sayornis', 'tyrannidae', 'Tyrannidae', 'Sayornis', 'Phoebes sit up straight and wag their tails. Then off they go to catch a bug!', 'Sayornis is a group of three flycatchers called phoebes. They wag their tails while they wait for insects. They often build on walls, under bridges and under the eaves of houses.', 'Sayornis holds the eastern, black and Say''s phoebes. They dip and wag the tail while perched and nest on ledges, which now include many buildings. An eastern phoebe was the first bird known to be marked in North America, by John James Audubon, who tied thread to its leg.', 'Sayornis is a small North American genus of tyrant flycatchers. Its songs develop normally in birds that never hear a tutor, and even in deafened birds, which made the eastern phoebe a key example of inborn song among the suboscines.', '45510885'),
           ('dryobates', 'picidae', 'Picidae', 'Dryobates', 'These are small black and white woodpeckers. They hang on to branches and tap for bugs.', 'Dryobates is a group of small woodpeckers, mostly black and white. The males usually have a little red on the head. The downy woodpecker and Nuttall''s woodpecker belong here.', 'Dryobates woodpeckers are small and pick insects from bark and thin branches. Similar-looking species share out the food by choosing different trees or different parts of a tree.', 'Dryobates was revived for a group of small woodpeckers once kept in Picoides, after molecular work found that genus to be mixed. D. nuttallii and D. scalaris are close relatives that hybridise where they meet.', '4425423'),
           ('melanerpes', 'picidae', 'Picidae', 'Melanerpes', 'These woodpeckers like acorns and fruit as well as bugs. Some keep a big store of food in a tree.', 'Melanerpes is a large group of American woodpeckers. Many eat acorns, fruit and insects, and some catch insects in the air. Several store food for the winter.', 'Melanerpes woodpeckers dig into wood for food less than many of their relatives do. They eat nuts and fruit, catch flying insects, and store food. Some species live in groups that share the work of raising the young.', 'Melanerpes holds more than twenty species, with its greatest variety in Central America and the Caribbean. Social systems run from simple pairs to the groups of M. formicivorus, in which several males and females may breed together. The name comes from Greek words for "black creeper".', '45509722'),
           ('nucifraga', 'corvidae', 'Corvidae', 'Nucifraga', 'Nutcrackers live in the mountains. They pull seeds out of pine cones with their long beaks.', 'Nucifraga is the group of nutcrackers. They live in mountain and northern forests. They pull seeds from pine cones and bury them in the ground for winter.', 'Nucifraga nutcrackers depend on the seeds of pines and carry many at a time. Seeds they never dig up can sprout, so some pines rely on nutcrackers to plant them.', 'Nucifraga has one species in North America and others across Eurasia. The bond between nutcrackers and stone pines, whose large wingless seeds sit in cones that do not open by themselves, is a leading example of mutual dependence between a bird and a tree.', '45509997'),
           ('bubo', 'strigidae', 'Strigidae', 'Bubo', 'These are big, strong owls. Some have feathers that stick up like horns.', 'Bubo is a group of large owls. It holds the great horned owl, the snowy owl and the eagle-owls of Europe, Asia and Africa. Most have tufts of feathers on the head that look like horns.', 'Bubo owls are powerful hunters that can take prey as big as a hare. They live in deserts, forests and Arctic tundra. They do not build nests of their own; many use old nests of other birds, or ledges.', 'Bubo includes the snowy owl (B. scandiacus), once placed alone in Nyctea, which DNA shows to be close to the great horned owl. Some authors would also move the fish owls here to keep the genus monophyletic.', '45510726'),
           ('buteo', 'accipitridae', 'Accipitridae', 'Buteo', 'These hawks have wide wings and short tails. They float in big slow circles in the sky.', 'Buteo is a group of broad-winged hawks. They soar in circles or wait on poles and trees, watching for small animals. The red-tailed hawk is one of them. In Europe, birds of this group are called buzzards.', 'Buteo hawks have broad wings and fairly short tails, a shape good for soaring. Many species come in light and dark forms, which makes them hard to name. In North America people sometimes call vultures "buzzards", but the true buzzards are these hawks.', 'Buteo holds close to thirty species over most of the world outside Australia. The genus probably arose in the Americas and spread to the Old World fairly recently. Plumage polymorphism is common and is thought to be kept up by several forms of selection.', '45511418'),
           ('cathartes', 'cathartidae', 'Cathartidae', 'Cathartes', 'These big dark birds have a super nose. They can smell their dinner from the sky!', 'Cathartes is a group of three American vultures. They find food by smell, which very few birds can do. The turkey vulture is the one that lives in North America.', 'Cathartes vultures fly low and follow the smell of dead animals, even under a forest roof where nothing can be seen. Other vultures sometimes follow them to a meal.', 'Cathartes holds C. aura, C. burrovianus and C. melambrotus. Field tests with hidden carrion, and the large size of their olfactory bulbs, confirm that they forage by smell. The name comes from the Greek for "purifier".', '45511375'),
           ('charadrius', 'charadriidae', 'Charadriidae', 'Charadrius', 'These little birds have dark stripes like necklaces. They run very fast on tiny legs.', 'Charadrius is a group of small plovers. Many have dark bands across the chest. They live on beaches, river banks and open ground, and lay eggs that look like stones.', 'Charadrius plovers nest on open ground and trust in camouflage. Many pretend to be hurt to draw enemies away from the nest. Several beach-nesting species are in trouble because people use the same beaches.', 'Charadrius in the wide sense used here is not monophyletic, and recent lists move many of its species to Anarhynchus. The killdeer stays in Charadrius in those treatments. Parental roles vary a good deal among the species.', '45509154'),
           ('meleagris', 'phasianidae', 'Phasianidae', 'Meleagris', 'Gobble, gobble! Turkeys are very big birds, and they sleep up in the trees.', 'Meleagris is the group of turkeys. There are only two living kinds: the wild turkey of North America, and the ocellated turkey of southern Mexico and Central America. Farm turkeys come from the wild turkey.', 'Meleagris holds two living species, both American. Males are much larger than females and display with a fanned tail and a gobbling call. People in Mexico tamed the wild turkey long before Europeans arrived.', 'Meleagris is closest to the grouse within Phasianidae. An extinct species, M. californica, is common in the fossil beds of southern California. Archaeological and genetic work points to domestication in Mexico, with a second centre in the American south-west.', '45510618'),
           ('anas', 'anatidae', 'Anatidae', 'Anas', 'These ducks tip upside down in the water to eat. All you can see is a tail!', 'Anas is a group of dabbling ducks. They feed at the top of the water or tip up to reach plants below, and seldom dive. The mallard, the pintail and some teal are in this group.', 'Anas ducks can spring straight up from the water into flight. Males are often colourful, and females are brown and hard to see on the nest. Both sexes have a bright patch on the wing called the speculum.', 'Anas was reduced when the shovelers, wigeons and several teal were moved to Spatula, Mareca and other genera. The mallard complex, with weakly separated species that hybridise freely, is a well-known problem for conservation where released mallards meet local species.', '45510553'),
           ('sceloporus', 'phrynosomatidae', 'Phrynosomatidae', 'Sceloporus', 'These lizards feel rough and spiky. They like to sit on fences and rocks in the sun.', 'Sceloporus is a large group of spiny lizards from North and Central America. Their scales have ridges and points. Many males have blue patches on the belly that they show to other males.', 'Sceloporus holds around a hundred species. Males warn rivals with push-ups that show their coloured bellies. Some species lay eggs, and others, often those of cold mountains, give birth to live young.', 'Sceloporus is notable for variation in chromosome number, which has been linked to its many species. Studies of S. occidentalis found that Lyme disease bacteria are killed in ticks that feed on it, although the effect on disease risk in the wild is complicated.', '19576'),
           ('elgaria', 'anguidae', 'Anguidae', 'Elgaria', 'These long lizards have a big head and tiny legs. They can bite, so we look and do not grab.', 'Elgaria is the group of western alligator lizards. They have long bodies, short legs, strong jaws and a fold of skin along each side. They live in western North America.', 'Elgaria lizards move with a snake-like wriggle and can hang on to branches with the tail. They will bite if held. One species, the northern alligator lizard, has live young, while the southern alligator lizard lays eggs.', 'Elgaria was separated from Gerrhonotus on anatomical and molecular grounds. Its centre of variety is Baja California and the neighbouring region. E. coerulea bears live young, and its relatives lay eggs.', '35993'),
           ('plestiodon', 'scincidae', 'Scincidae', 'Plestiodon', 'Some of these shiny skinks have bright blue tails when they are young.', 'Plestiodon is a group of skinks from North America and eastern Asia. Many are striped, and the young of many species have bright blue tails. The blue often fades as they grow up.', 'Plestiodon skinks hide under stones, bark and leaves. The bright tail of the young may draw an attack to a part they can lose and grow again. In many species the mother stays with her eggs until they hatch.', 'Plestiodon was split from Eumeces when that genus proved not to be monophyletic. Its spread across eastern Asia and North America reflects past movement over the Bering land bridge. The P. skiltonianus group shows repeated evolution of similar body forms.', '35582'),
           ('pituophis', 'colubridae', 'Colubridae', 'Pituophis', 'These big snakes can hiss very loudly. They are trying to say, "Go away, please!"', 'Pituophis is a group of large North American snakes: the gopher snakes, bullsnakes and pine snakes. They squeeze their prey. When scared they hiss, puff up and shake their tails, so people often mistake them for rattlesnakes.', 'Pituophis snakes hunt rodents, often inside burrows. A flap in the windpipe makes the hiss especially loud. The act of looking and sounding like a rattlesnake may protect them from enemies, but it also gets many of them killed by people.', 'Pituophis has a rostral scale and skull suited to digging. The vibrating epiglottal keel that makes the loud hiss is unusual among snakes. How many species it should hold is still argued, since named forms often blend where they meet.', '35537'),
           ('crotalus', 'viperidae', 'Viperidae', 'Crotalus', 'These snakes have a rattle on the tail. If you hear a rattle or see one, stop, back away, and tell a grown-up. Their bite is very dangerous.', 'Crotalus is a group of rattlesnakes. All of them are venomous. The rattle is made of hard, hollow rings, and a new one is added each time the snake sheds its skin. A rattlesnake does not always rattle before it bites, so never go close.', 'Crotalus holds most of the rattlesnakes. The rattle is made of loosely linked segments of keratin. You cannot count its rings to learn a snake''s age, because a snake may shed several times a year and rings break off. The young are born live and are venomous from birth.', 'Crotalus is one of two rattlesnake genera, with Sistrurus, and is most varied in the highlands of Mexico. The rattle arose once. Venoms range from mostly tissue-damaging to mostly nerve-blocking, with differences even between populations of one species. The former C. viridis complex has been split into several species, C. oreganus among them.', '15711'),
           ('contia', 'colubridae', 'Colubridae', 'Contia', 'These are little snakes that like slugs for dinner. The tail has a tiny point at the end.', 'Contia is a small group of snakes from the west coast of North America. They have a sharp scale at the tip of the tail. They eat slugs and hide under logs, boards and stones.', 'Contia holds two small, secretive species. Long teeth help them hold slippery slugs. They come out when the ground is cool and damp, a time when many other snakes are hidden away.', 'Contia was thought to hold one species until C. longicaudae, the forest sharp-tailed snake, was described in 2010. It belongs to the dipsadine line, which is mostly tropical, and so is a relict in western North America.', '35661'),
           ('lampropeltis', 'colubridae', 'Colubridae', 'Lampropeltis', 'Some of these snakes have stripes or rings. Kingsnakes even eat other snakes!', 'Lampropeltis is a group of kingsnakes and milksnakes from the Americas. Many have bold bands or rings. They squeeze their prey, and kingsnakes can eat other snakes, even rattlesnakes.', 'Lampropeltis kingsnakes can survive the bites of the pit vipers they eat. Some species have red, black and pale rings that look like those of venomous coral snakes, which may keep enemies away.', 'Lampropeltis has been revised heavily: the common kingsnake was divided into several species in 2009, with L. californiae among them. Resistance to pit viper venom comes from proteins in the blood. Tricoloured species are a standard case in the study of coral snake mimicry.', '17021'),
           ('thamnophis', 'colubridae', 'Colubridae', 'Thamnophis', 'Garter snakes have long stripes like ribbons. They like to live near water.', 'Thamnophis is a group of striped snakes from North and Central America. Most live near water and eat frogs, fish, worms or slugs. They give birth to live babies.', 'Thamnophis holds more than thirty species. Most have three pale stripes. In cold places great numbers may spend the winter together underground. Their saliva is mildly toxic to small prey.', 'Thamnophis belongs to Natricinae. Some populations resist tetrodotoxin through changes in their sodium channels, which lets them eat poisonous newts, and the matched rise of toxin and resistance is a leading example of an evolutionary arms race. Duvernoy''s gland secretions are active on prey.', '32426'),
           ('trachemys', 'emydidae', 'Emydidae', 'Trachemys', 'Sliders sit on logs in the sun. When they get scared, they slide into the water. Splash!', 'Trachemys is the group of slider turtles. They live in ponds and slow rivers in the Americas. They got their name because they slide into the water when they are frightened.', 'Trachemys sliders live from the United States to South America. People have carried them around the world as pets, and those that were let go now compete with local turtles in many places.', 'Trachemys has a complicated taxonomy, with many named forms in Mexico, Central America and the Caribbean. T. scripta hybridises with local species where it has been released. It is widely used in research on sex determination by temperature and on surviving without oxygen in winter.', '14535'),
           ('actinemys', 'emydidae', 'Emydidae', 'Actinemys', 'These are quiet brown turtles. They have lived in western ponds for a very long time.', 'Actinemys is the group of western pond turtles. They live only on the west coast of North America. They bask on logs and rocks and dive in when they see someone coming.', 'Actinemys holds the native pond turtles of the Pacific coast. They have lost much of their wetland home, and introduced bullfrogs and turtles add to their troubles.', 'Actinemys has been treated as one species or two, a northern A. marmorata and a south-western A. pallida, split on genetic evidence in 2014. Its placement has moved between Clemmys, Emys and Actinemys, and it is close to the European pond turtle and Blanding''s turtle.', '2815685')
         ) AS v (name, parent, taxonomic_family, taxonomic_genus, description_preschool, description_elementary, description_secondary, description_university, eol_page_id)
    JOIN vertebrate_family p ON p.name = v.parent;

    INSERT INTO vertebrate_genus_common_name (genus_id, label, locale)
    SELECT p.id, v.label, v.locale
    FROM (VALUES
           ('aphelocoma', 'scrub-jays', 'en'),
           ('turdus', 'true thrushes', 'en'),
           ('haemorhous', 'American rosefinches', 'en'),
           ('mimus', 'mockingbirds', 'en'),
           ('sayornis', 'phoebes', 'en'),
           ('nucifraga', 'nutcrackers', 'en'),
           ('bubo', 'horned owls and eagle-owls', 'en'),
           ('meleagris', 'turkeys', 'en'),
           ('anas', 'dabbling ducks', 'en'),
           ('sceloporus', 'spiny lizards', 'en'),
           ('elgaria', 'western alligator lizards', 'en'),
           ('pituophis', 'gopher, bull and pine snakes', 'en'),
           ('crotalus', 'rattlesnakes', 'en'),
           ('contia', 'sharp-tailed snakes', 'en'),
           ('lampropeltis', 'kingsnakes and milksnakes', 'en'),
           ('thamnophis', 'garter snakes', 'en'),
           ('trachemys', 'sliders', 'en'),
           ('actinemys', 'western pond turtles', 'en')
         ) AS v (name, label, locale)
    JOIN vertebrate_genus p ON p.name = v.name;

    INSERT INTO vertebrate_species (name, genus_id, epithet, description_preschool, description_elementary, description_secondary, description_university, eol_page_id)
    SELECT v.name, p.id, v.epithet, v.description_preschool, v.description_elementary, v.description_secondary, v.description_university, v.eol_page_id
    FROM (VALUES
           ('calypte-anna', 'calypte', 'anna', 'This tiny bird has a shiny pink head and throat. It drinks from flowers and can stop still in the air.', 'Anna''s hummingbird is only about as long as your finger. The male''s throat and crown shine rose-red, and look black when the light changes. To show off, he climbs high, dives fast and makes a loud pop at the bottom. The mother builds a tiny cup of plant fluff and spider web and hides it with lichen.', 'Anna''s hummingbird lives in gardens, parks, chaparral and open woods. It feeds on nectar and small insects. On cold nights it may become torpid, a deep rest that saves energy. Nesting can begin as early as December, long before most other birds. The female is green above and grey below, often with a few red spots on the throat.', 'Calypte anna is a hummingbird of the Pacific coast whose crown and gorget are both iridescent in the adult male. Courtship includes a steep display dive ending in a sharp sound. The nest is a compact cup of plant fibre bound with spider silk, camouflaged with lichen, and the young are altricial. Nocturnal torpor lowers energy use between feeding periods.', '45509651'),
           ('aphelocoma-californica', 'aphelocoma', 'californica', 'This blue jay loves acorns. It hides them in the ground to eat another day.', 'The California scrub-jay has a blue head, wings and tail, a grey back and a white throat. It has no crest. It buries acorns and digs them up later. It has a loud, scratchy call that sounds like a question.', 'California scrub-jays live in oak woods, scrub, riverside woods and leafy suburbs. They eat insects, acorns, fruit and seeds, and take other small animals now and then. A pair stays on its territory all year. When one finds a dead jay it calls others in with loud screams.', 'Aphelocoma californica is a territorial, food-storing corvid of the Pacific states, separated from Woodhouse''s scrub-jay in 2016. Older accounts, including some used here, treat the wider western scrub-jay. Pairs hold territories through the year. Buried acorns that are not recovered can germinate, which links the species to oak regeneration. The young are altricial.', '45509986'),
           ('turdus-migratorius', 'turdus', 'migratorius', 'This bird has a red tummy. It runs across the grass and pulls up worms!', 'The American robin has a brick-red chest and a grey or brown back. It runs across lawns, stops, and looks for earthworms. It makes a strong nest of grass and mud and lays pale blue eggs. Young robins have spotted chests.', 'American robins live in towns, gardens, farms and forests. They eat worms and insects, and turn to berries in winter, when they gather in large flocks that roost together. The song is a string of rising and falling notes, often heard before first light. The nest is a cup of grass and twigs made solid with mud.', 'Turdus migratorius is a widespread North American thrush that shifts between invertebrates in the breeding season and fruit in winter. It finds earthworms mainly by sight. The clutch is usually four unmarked blue eggs in a mud-walled cup, and the young are altricial, with the spotted breast typical of juvenile thrushes.', '45510233'),
           ('haemorhous-mexicanus', 'haemorhous', 'mexicanus', 'The boy finch has a red head and chest. He sings a long, happy song from high up.', 'The house finch lives near people in many towns. The male has a red forehead, throat and chest, though some are orange or yellow. The female is brown with blurry stripes. They eat seeds, buds and fruit, and they feed seeds to their chicks too.', 'House finches began as birds of dry western country and are now common in towns, cities and farmland. They nest in conifers, cactus, ivy, hanging planters and even old nests of other birds. The male sings a long, warbling song and may flutter up and glide down as he sings. Blurry stripes below tell the female from a house sparrow.', 'Haemorhous mexicanus feeds almost wholly on plant matter: seeds, buds, flower parts and fruit, and unusually for a songbird it raises its altricial young on regurgitated seeds. Male colour runs from red to yellow. Nest sites are very flexible, which has helped the species to live beside people. Older literature uses the name Carpodacus mexicanus.', '45510335'),
           ('zenaida-macroura', 'zenaida', 'macroura', 'Coo, coo, coo! This soft brown dove sounds a little sad. Its wings whistle when it flies away.', 'The mourning dove is slim and grey-brown, with black spots on its wings and a long pointed tail. It got its name from its sad cooing. It eats seeds from the ground. Both parents feed the chicks a special milk made in the throat.', 'Mourning doves live on farms, in towns, in open woods and in grassland. Seeds make up nearly all their food. A dove fills its crop quickly, then rests while it digests, and swallows grit to grind the hard seeds. The nest is a flimsy platform of twigs, usually with two white eggs. A parent may pretend to have a broken wing to lead a hunter away.', 'Zenaida macroura is a granivorous dove whose diet is almost entirely seeds. Both sexes produce crop milk for the altricial squabs. The clutch is typically two eggs on a loose twig platform. Rapid crop filling followed by digestion at rest shortens the time spent exposed on open ground. Distraction display by broken-wing feigning has been reported.', '45509402'),
           ('mimus-polyglottos', 'mimus', 'polyglottos', 'This grey bird is a copycat. It can sing like other birds, and even bark like a dog!', 'The northern mockingbird is slim and grey, with a long tail and white patches that flash in its wings. It copies other birds, barking dogs, sirens and squeaky gates. It says each sound three times or more. In the nesting season it may sing all night.', 'Mockingbirds live in towns, farms, thickets, woodland edges and desert brush. They eat insects and fruit. They are bold at the nest and will chase cats and even people. On the ground a mockingbird runs, stops, and half opens its wings to show the white patches; nobody is sure why.', 'Mimus polyglottos is a diurnal mimid noted for vocal copying, with phrases usually repeated three or more times, and for nocturnal song in the breeding season. The diet is divided between arthropods and fruit. It builds an open cup, and the young are altricial. Nest defence is vigorous, including attacks on much larger animals.', '45510149'),
           ('sayornis-nigricans', 'sayornis', 'nigricans', 'This little black bird has a white tummy. It wags its tail, zooms out, and snaps up a fly!', 'The black phoebe is dark all over with a white belly. It sits up straight, dips its tail, and darts out to catch insects. You will usually see it near water. It builds a cup of mud on a wall, a cliff or a bridge.', 'Black phoebes are rarely far from water: a stream, a pond, a ditch or even a water trough. They hunt from a low perch and take insects in the air, then cough up the hard parts as pellets. The mud nest is often used again in later years. The song is a thin, buzzy "pi-tsee".', 'Sayornis nigricans is a sallying insectivore tied to water, which supplies both prey and the mud for its nest. The adherent cup of mud and plant fibre is set on a sheltered vertical face, now often a building or a bridge, and is frequently reused. The young are altricial. Small fish are taken on occasion.', '45510887'),
           ('dryobates-nuttallii', 'dryobates', 'nuttallii', 'This small woodpecker has black and white stripes. It taps on oak trees to find bugs.', 'Nuttall''s woodpecker is small and black and white, with stripes across its back. The male has a red patch on his head. It lives mostly in oak trees, but it eats few acorns. It looks for insects in the bark.', 'Nuttall''s woodpecker lives in wooded canyons, foothills and riverside trees, nearly always close to oaks. Males search trunks and big limbs, and females work the small branches and twigs, so a pair does not compete for food. The male does most of the digging of a new nest hole each year and sits on the eggs at night.', 'Dryobates nuttallii is closely tied to oak woodland, yet acorns form little of its diet, which is mainly insects with some fruit. The sexes divide the foraging space, males on trunks and large limbs and females on smaller branches. A new cavity is dug each year, mostly by the male. The young are altricial.', '912560'),
           ('melanerpes-formicivorus', 'melanerpes', 'formicivorus', 'This woodpecker has a funny clown face and a red cap. It pokes acorns into little holes in a tree!', 'The acorn woodpecker has a red cap, white eyes and a black and white face. It drills small holes in a tree and pushes an acorn into each one. A big storage tree, called a granary, can hold thousands. The whole family guards it.', 'Acorn woodpeckers live in family groups wherever there are oaks. One granary tree can have up to about fifty thousand holes and be used for generations. Acorns are about half of the year''s food, and the birds also catch insects in the air, eat fruit and sip sap. Several adults share the work of sitting on the eggs and feeding the chicks.', 'Melanerpes formicivorus is a cooperative breeder whose groups defend communal acorn stores. The granary, built up over generations, is a resource that favours staying in the family group. Several adults incubate and feed at a single nest cavity, and the young are altricial. The range follows the oaks from Oregon to Colombia.', '45509727'),
           ('nucifraga-columbiana', 'nucifraga', 'columbiana', 'This grey mountain bird stuffs its throat with pine seeds. It hides them, and it remembers where they are!', 'Clark''s nutcracker is a pale grey bird with black and white wings and a long, sharp beak. It lives high in the mountains. It can carry up to 90 pine seeds at once in a pouch in its throat. It hides thousands of them and finds them again months later.', 'Clark''s nutcrackers may bury thirty thousand seeds or more in a season, a few in each place, and can find them up to nine months later. Seeds that are left behind may sprout, so the birds help pine forests to spread. They nest in late winter while snow is still on the ground. The call is a harsh "kraaaa".', 'Nucifraga columbiana is a corvid of the high western mountains, dependent on conifer seeds stored in scattered caches and recovered by spatial memory. It disperses the wingless seeds of several pines. Stored food allows breeding in late winter. The nest is a deep lined cup on a platform of twigs, and the young are altricial.', '45509998'),
           ('bubo-virginianus', 'bubo', 'virginianus', 'This big owl has feathers that look like horns. At night it says, "Hoo, hoo-hoo, hoo!"', 'The great horned owl is large, with yellow eyes and two tufts of feathers on its head. It hunts at night, sitting high up and swooping down without a sound. It eats rabbits, mice, birds and even skunks. It does not build a nest; it moves into an old one.', 'Great horned owls live almost everywhere, from swamps to deserts, forests and towns. They hear very well and see well in dim light. They nest very early, often in late winter, in the old nest of a hawk, crow, heron or squirrel. In cold places an owl may store prey and later thaw it by sitting on it.', 'Bubo virginianus is a generalist predator with a very wide prey range, from invertebrates to mammals as well defended as porcupines. Activity is mainly nocturnal and crepuscular, and one account also records daytime activity. It uses existing nests, ledges and cavities. The young are altricial in the broad sense, staying in the nest under parental care.', '45510728'),
           ('buteo-jamaicensis', 'buteo', 'jamaicensis', 'This big hawk has a red tail. It sits on a pole and watches for mice.', 'The red-tailed hawk has wide wings and, when it is grown up, a rusty red tail. It often sits on a pole by the road or soars over a field. It eats mice, squirrels and other small animals. Its cry is a long, hoarse scream.', 'Red-tailed hawks live in open country with high places to sit. They hunt mostly by watching from a perch and swooping down. Their colours vary from nearly white to almost black, and young birds have brown, barred tails. Pairs often stay together for years and court by soaring in circles together.', 'Buteo jamaicensis is a perch-hunting and soaring buteo with great variation in plumage. Small mammals, chiefly rodents, are the core of the diet, with birds and reptiles. The large stick nest is an open cup set in a tall tree, on a ledge or on a building. The young are altricial, and pair bonds often last for years.', '45511426'),
           ('cathartes-aura', 'cathartes', 'aura', 'This big dark bird has a bare red head. It eats animals that have already died. It keeps the land clean!', 'The turkey vulture is a large dark bird with a small red head. It floats in the sky with its wings held up in a V. It finds dead animals by smell, which few birds can do. It does not build a nest. It lays its eggs in a cave, a hollow log or an old building.', 'Turkey vultures ride rising warm air for hours with hardly a flap. They search alone by day and may roost at night with hundreds of others. They are nearly silent and can only hiss and grunt. When threatened a vulture may throw up its smelly meal at the attacker or play dead. By eating carrion they help it to break down.', 'Cathartes aura is an obligate scavenger that finds carrion by smell as well as sight and prefers it fresh. Soaring on wings held in a shallow dihedral keeps the cost of searching low. It builds little or no nest, laying on the floor of a cave, hollow log or abandoned building, and the young are altricial.', '45511376'),
           ('charadrius-vociferus', 'charadrius', 'vociferus', 'This bird shouts its own name: kill-deer! If you come near its nest, it pretends to have a hurt wing.', 'The killdeer is brown and white with two black bands across its chest. It lays its eggs on the bare ground, where they look like stones. When danger comes, it drags one wing as if it is hurt and leads the danger away. Then it flies off! The chicks can run soon after they hatch.', 'Killdeer live on open ground such as fields, lawns, mudflats and shores, and sometimes nest on gravel roofs. They run a few steps, stop, and run again, pecking up beetles, worms and caterpillars. They may follow a plough for grubs. The downy chicks leave the nest soon after hatching and find their own food while both parents watch over them.', 'Charadrius vociferus is a plover that has moved well away from water into farmland and towns. It feeds by run-stop-peck foraging, by day and by night. The nest is a scrape with little or no lining. The young are precocial. The broken-wing display is among the best known examples of distraction behaviour in birds.', '45509159'),
           ('meleagris-gallopavo', 'meleagris', 'gallopavo', 'Gobble, gobble! The boy turkey opens his tail like a big fan and struts about.', 'The wild turkey is a very large bird that walks on the ground. In spring the male fans his tail, drops his wings and struts. His gobble can be heard about a mile away. Turkeys look for acorns, seeds and insects in the leaves. At night they fly up into trees to sleep.', 'Wild turkeys live in woods with open clearings. They scratch through fallen leaves, and acorns are a favourite food. They usually walk or run, but they are strong fliers too. The hen nests on the ground, and her chicks, called poults, can walk and feed themselves within a day of hatching.', 'Meleagris gallopavo is a large phasianid with strong sexual dimorphism and an elaborate strutting display. The diet is mostly plant matter, with mast important, and insects are taken as well. It nests on the ground, the young are precocial, and adults roost in trees. It is the ancestor of the domestic turkey.', '45510619'),
           ('anas-platyrhynchos', 'anas', 'platyrhynchos', 'Quack, quack! The boy duck has a shiny green head. The baby ducks swim after their mother.', 'The mallard is a common duck of ponds and parks. The male has a shiny green head and a white ring on his neck. The female is speckled brown, and she is the one who quacks loudly. To eat, a mallard tips up with its tail in the air. Ducklings can walk and swim when they hatch.', 'Mallards live on ponds, marshes, rivers and park lakes, and visit farm fields for spilled grain. The bill has a toothed edge that lets water run out and keeps the food in. They eat water plants, seeds, acorns and small water animals. The mother leads her ducklings to water within about a day.', 'Anas platyrhynchos is a dabbling duck that feeds at the surface or by tipping up and seldom dives. It usually nests on the ground, sometimes in a stump or tree hollow, and the young are precocial. It is the ancestor of most domestic ducks, and it hybridises readily with its close relatives.', '45510559'),
           ('sceloporus-occidentalis', 'sceloporus', 'occidentalis', 'This lizard does push-ups in the sun! The boys have bright blue tummies.', 'The western fence lizard sits on fences, rocks and logs to get warm. The male has blue patches on his belly and throat. He bobs his head and does push-ups to tell other males to keep out. If something grabs its tail, the tail can snap off, and a new one grows.', 'Western fence lizards live in open, sunny places from woodland to back gardens. They eat insects and spiders. A cold lizard can look almost black until the sun has warmed it. The scales are rough and pointed. The sagebrush lizard and other spiny lizards look much like it. The female lays eggs.', 'Sceloporus occidentalis is a diurnal, egg-laying phrynosomatid that warms itself by basking and darkens when cold. Territorial males signal with head bobs and push-ups that show blue ventral patches. The diet is arthropods. Tail loss and regrowth is a common defence. Its Lyme disease connection has made it one of the better studied lizards of the west.', '790717'),
           ('elgaria-multicarinata', 'elgaria', 'multicarinata', 'This long lizard wiggles like a snake. It can bite, so look and do not grab.', 'The southern alligator lizard has a long body, short legs and dark bands across its back. It can tuck in its legs and wriggle like a snake. It climbs with help from its tail. It will bite if you catch it, so it is best to watch it and leave it be.', 'Southern alligator lizards hide under rocks, logs and boards in grassland, chaparral and oak woods. They eat insects, spiders, other lizards and small mammals. They are out by day, and in hot weather also at dusk and at night. The eyes are pale yellow, and the look-alike northern alligator lizard has darker ones. The female lays eggs.', 'Elgaria multicarinata is an egg-laying anguid with a slightly prehensile tail and strong jaws. It is mostly diurnal, with crepuscular and nocturnal activity in warm weather. When caught it bites, voids on its captor or sheds its tail. Toxin-type proteins have been found in the oral glands of some of its relatives; the sources used here report the species as not venomous.', '794874'),
           ('plestiodon-skiltonianus', 'plestiodon', 'skiltonianus', 'This shiny little lizard has a bright blue tail when it is young. The tail can pop off and wiggle!', 'The western skink is smooth and shiny, with cream and brown stripes. Young skinks have a bright blue tail that fades as they grow. If something grabs the tail it breaks off and thrashes about while the skink runs away. The mother guards her eggs until they hatch.', 'Western skinks live in grassland, open woods and brush, in sunny spots with stones to hide under. They are out by day but shy, and spend much time in burrows. They eat insects and other small animals. A quick look at the blue tail makes some people think they have seen a small blue snake. The tail is not a sign of venom.', 'Plestiodon skiltonianus is a diurnal, secretive skink whose juvenile tail colour is thought to draw attacks to a part that can be shed. The female lays two to ten eggs and stays with them until they hatch. Gilbert''s skink is similar and overlaps with it in part of its range.', '47048070'),
           ('pituophis-catenifer', 'pituophis', 'catenifer', 'This big snake hisses and shakes its tail. It is pretending to be a rattlesnake! We stay far back from every snake.', 'The gopher snake is large and tan with dark blotches. When it is scared it hisses, flattens its head and shakes its tail in the leaves, so it looks and sounds like a rattlesnake. It has no rattle. If you are not sure which snake it is, treat it as a rattlesnake and stay away.', 'Gopher snakes live in grassland, brush, woods, farmland and gardens. They spend most of their time underground, hunting gophers and other small animals in their burrows, and they squeeze their prey. They also climb and swim well. A gopher snake has no venom, but it can give a painful bite to defend itself. The female lays eggs.', 'Pituophis catenifer is a large constrictor that forages in burrows, chiefly for mammals, and also takes birds, eggs and lizards. Its defensive display, with hissing, head-flattening and tail vibration, resembles that of a rattlesnake. It is mainly diurnal, with nocturnal activity in hot weather. It lays eggs.', '47046707'),
           ('crotalus-oreganus', 'crotalus', 'oreganus', 'This snake has a rattle on its tail. Its bite is very dangerous. If you see it, stop, back away, and tell a grown-up.', 'The northern Pacific rattlesnake has a heavy body, a thin neck and a wide head shaped like a triangle. The rattle is a warning, but the snake may stay quiet, so no sound does not mean you are safe. It does not want to bite people. Keep far away, never touch it, even if it looks dead, and tell an adult.', 'This rattlesnake lives on rocky hillsides and in grassland, woods and mountain forest. It hunts small mammals, birds, lizards and frogs. In hot weather it is out mostly at dusk and at night, and in milder weather by day. A bite can cause serious injury or death and is always an emergency. The young are born live. The gopher snake looks like it, so keep away from both.', 'Crotalus oreganus is a pit viper of the Pacific states with medically significant venom. It relies on camouflage and may not rattle before it strikes. Rival males wrestle in a combat dance. It bears live young and shelters in burrows and rock crevices through the cold months. It was split from the Crotalus viridis complex.', '289213'),
           ('contia-tenuis', 'contia', 'tenuis', 'This little snake has a tiny point on its tail. It loves to eat slugs. We look, but we do not touch.', 'The common sharp-tailed snake is small, shiny and reddish-brown or grey. It is about as long as a ruler. Its tail ends in a sharp little spine. It eats slugs and hides under logs, bark and stones in damp woods. It likes cool, wet weather.', 'Sharp-tailed snakes are secretive, and several may share one hiding place. They come out when the ground is cool and damp and stay underground in the dry summer. Long teeth help them hold slippery slugs. Underneath they have neat black and pale bars. The female lays eggs.', 'Contia tenuis is a small egg-laying snake that specialises in slugs and is most active in cool, wet conditions. The tail spine may help it brace itself while it handles prey. C. longicaudae, described in 2010, is very similar with a longer tail. No study of its oral secretions was found for this catalogue, so its venom is left as not known.', '454890'),
           ('lampropeltis-californiae', 'lampropeltis', 'californiae', 'This shiny snake has stripes or rings. It even eats other snakes!', 'The California kingsnake is smooth and glossy, usually with rings of dark brown or black and white or pale yellow. It squeezes its prey. It eats other snakes, even rattlesnakes, and their venom does not hurt it much. When it is scared it may shake its tail or roll into a ball.', 'California kingsnakes live in forest, chaparral, grassland, marsh, desert, farmland and the edges of towns. They eat snakes, lizards, eggs, birds, frogs and small mammals. They are out by day, at dusk or at night, depending on the heat. Colours and patterns vary a great deal. The female lays eggs.', 'Lampropeltis californiae is an egg-laying constrictor with a very broad diet that includes venomous snakes, to whose venom it is resistant. It was raised from a subspecies of the common kingsnake in 2009. Pattern varies strongly, with ringed and striped forms. Defence includes tail vibration, hissing and balling up with the head hidden.', '1280648'),
           ('thamnophis-sirtalis', 'thamnophis', 'sirtalis', 'This snake has long stripes like ribbons. It swims very well. We watch it and let it go on its way.', 'The common garter snake usually has three pale stripes along a dark body, and some have red bars on the sides. It lives near ponds and streams and eats frogs, fish and worms. If you pick it up it may bite and make a bad smell, so just watch it. Its babies are born alive.', 'Garter snakes live near water and in wet meadows, and they swim away from danger. Their mild venom is not dangerous to most people, but a bite can swell and itch. Some eat poisonous newts and can hold the newts'' poison in their own bodies. In cold places large numbers spend the winter coiled together for warmth.', 'Thamnophis sirtalis is a live-bearing natricine that feeds on amphibians, fish and invertebrates. Its oral secretions are mildly toxic, and local swelling has been reported after prolonged bites, although many guides call it harmless. Some populations resist newt tetrodotoxin and hold it in their tissues. Large groups gather to overwinter in northern parts of the range.', '1055202'),
           ('trachemys-scripta', 'trachemys', 'scripta', 'This turtle sits on a log in the sun with its friends. Wash your hands if you touch one!', 'The pond slider is a turtle with yellow marks and often a red patch behind each eye. It sits on logs in a group and slides into the water when it is scared. Young sliders eat mostly small animals, and older ones eat more plants. Turtles can carry germs, so wash your hands after touching one.', 'Pond sliders live in calm, weedy ponds, lakes and slow rivers. They come from the south-eastern and central United States and northern Mexico, and people have let them go in many other places, the west coast among them. There they live beside the native pond turtle. The back edge of a slider''s shell is notched, while the native turtle''s is smooth.', 'Trachemys scripta is an egg-laying emydid whose diet moves from mostly animal when young towards plants when adult. The red-eared form, T. s. elegans, has been spread widely through the pet trade and is established far outside its native range, where it may compete with native turtles. It can carry Salmonella, which is a risk to children who handle it.', '52570494'),
           ('actinemys-marmorata', 'actinemys', 'marmorata', 'This brown turtle lives in quiet ponds. It has to go under the water to swallow its food!', 'The northwestern pond turtle has a low, smooth shell of olive or dark brown. It has no red stripe by its eye. It sits on logs and rocks to get warm and slides into the water when anyone comes. It can swallow only under water. It can live for decades.', 'Northwestern pond turtles live in ponds and slow streams and eat insects, tadpoles, fish, plants and dead animals. They carry food caught on land back to the water to swallow it. Some spend the winter in mud, breathing through their skin. They lay their eggs on land. One breeding female was at least fifty-five years old.', 'Actinemys marmorata is an omnivorous, egg-laying emydid native to the Pacific states. It basks by day, defending good spots with an open-mouthed threat. It can overwinter in mud while taking up oxygen through the skin. The slider introduced from the east shares its habitat and is told apart by the red patch behind the eye and the notched rear edge of its shell.', '52231874')
         ) AS v (name, parent, epithet, description_preschool, description_elementary, description_secondary, description_university, eol_page_id)
    JOIN vertebrate_genus p ON p.name = v.parent;

    INSERT INTO vertebrate_species_common_name (species_id, label, locale)
    SELECT p.id, v.label, v.locale
    FROM (VALUES
           ('calypte-anna', 'Anna''s hummingbird', 'en'),
           ('aphelocoma-californica', 'California scrub-jay', 'en'),
           ('turdus-migratorius', 'American robin', 'en'),
           ('haemorhous-mexicanus', 'house finch', 'en'),
           ('zenaida-macroura', 'mourning dove', 'en'),
           ('mimus-polyglottos', 'northern mockingbird', 'en'),
           ('sayornis-nigricans', 'black phoebe', 'en'),
           ('dryobates-nuttallii', 'Nuttall''s woodpecker', 'en'),
           ('melanerpes-formicivorus', 'acorn woodpecker', 'en'),
           ('nucifraga-columbiana', 'Clark''s nutcracker', 'en'),
           ('bubo-virginianus', 'great horned owl', 'en'),
           ('buteo-jamaicensis', 'red-tailed hawk', 'en'),
           ('cathartes-aura', 'turkey vulture', 'en'),
           ('charadrius-vociferus', 'killdeer', 'en'),
           ('meleagris-gallopavo', 'wild turkey', 'en'),
           ('anas-platyrhynchos', 'mallard', 'en'),
           ('sceloporus-occidentalis', 'western fence lizard', 'en'),
           ('sceloporus-occidentalis', 'blue-belly', 'en'),
           ('elgaria-multicarinata', 'southern alligator lizard', 'en'),
           ('plestiodon-skiltonianus', 'western skink', 'en'),
           ('pituophis-catenifer', 'gopher snake', 'en'),
           ('crotalus-oreganus', 'northern Pacific rattlesnake', 'en'),
           ('crotalus-oreganus', 'western rattlesnake', 'en'),
           ('contia-tenuis', 'common sharp-tailed snake', 'en'),
           ('lampropeltis-californiae', 'California kingsnake', 'en'),
           ('thamnophis-sirtalis', 'common garter snake', 'en'),
           ('trachemys-scripta', 'pond slider', 'en'),
           ('trachemys-scripta', 'red-eared slider', 'en'),
           ('actinemys-marmorata', 'northwestern pond turtle', 'en')
         ) AS v (name, label, locale)
    JOIN vertebrate_species p ON p.name = v.name;

    INSERT INTO vertebrate_diet (id, subject_rank, subject)
    VALUES
           ('019b6a00-001c-704d-bdac-3e3281882134', 'SPECIES', 'calypte-anna'),
           ('019b6a00-0026-7b16-9310-d76838c41ed5', 'SPECIES', 'aphelocoma-californica'),
           ('019b6a00-0022-73e8-be72-c5d409d5301e', 'SPECIES', 'turdus-migratorius'),
           ('019b6a00-0024-7a15-925c-f8ed1993b7bc', 'SPECIES', 'haemorhous-mexicanus'),
           ('019b6a00-0020-7e69-a9c7-4d0ca4217158', 'SPECIES', 'zenaida-macroura'),
           ('019b6a00-0021-7f68-bb8d-f6d0d2592c13', 'SPECIES', 'mimus-polyglottos'),
           ('019b6a00-0022-7766-94f5-32cb649888c9', 'SPECIES', 'sayornis-nigricans'),
           ('019b6a00-0023-7c55-98f0-d9737debff51', 'SPECIES', 'dryobates-nuttallii'),
           ('019b6a00-0027-7f36-b603-9e10218a8c20', 'SPECIES', 'melanerpes-formicivorus'),
           ('019b6a00-0024-72cc-836c-cb298721ec33', 'SPECIES', 'nucifraga-columbiana'),
           ('019b6a00-0020-7444-84fb-3ccb29fa2afe', 'SPECIES', 'bubo-virginianus'),
           ('019b6a00-0021-77bc-b84f-ae1faca3ec78', 'SPECIES', 'buteo-jamaicensis'),
           ('019b6a00-001e-7112-8038-8c9a3b34e55e', 'SPECIES', 'cathartes-aura'),
           ('019b6a00-0024-7b0f-9c05-a604bb286c25', 'SPECIES', 'charadrius-vociferus'),
           ('019b6a00-0023-79d6-aa6f-2bf845b5ab81', 'SPECIES', 'meleagris-gallopavo'),
           ('019b6a00-0022-7467-9521-27facad22d77', 'SPECIES', 'anas-platyrhynchos'),
           ('019b6a00-0027-7a76-b2db-ac0626923181', 'SPECIES', 'sceloporus-occidentalis'),
           ('019b6a00-0025-7327-9c8b-92420dbb94d0', 'SPECIES', 'elgaria-multicarinata'),
           ('019b6a00-0027-7ce5-a10d-2797a15b46ba', 'SPECIES', 'plestiodon-skiltonianus'),
           ('019b6a00-0023-7d94-8a80-7dd89324776d', 'SPECIES', 'pituophis-catenifer'),
           ('019b6a00-0021-7303-b6a0-305306c11aba', 'SPECIES', 'crotalus-oreganus'),
           ('019b6a00-001d-7742-aee2-d90d1549c81f', 'SPECIES', 'contia-tenuis'),
           ('019b6a00-0028-7784-962f-05848c8cd44d', 'SPECIES', 'lampropeltis-californiae'),
           ('019b6a00-0023-70f1-bc72-6687f124d757', 'SPECIES', 'thamnophis-sirtalis'),
           ('019b6a00-0021-7167-bd97-1ff19fe893df', 'SPECIES', 'trachemys-scripta'),
           ('019b6a00-0023-7b28-9112-730959583bae', 'SPECIES', 'actinemys-marmorata');

    INSERT INTO vertebrate_diet_food (diet_id, food)
    VALUES
           ('019b6a00-001c-704d-bdac-3e3281882134', 'INVERTEBRATES'),
           ('019b6a00-001c-704d-bdac-3e3281882134', 'NECTAR'),
           ('019b6a00-0026-7b16-9310-d76838c41ed5', 'FRUIT'),
           ('019b6a00-0026-7b16-9310-d76838c41ed5', 'INVERTEBRATES'),
           ('019b6a00-0026-7b16-9310-d76838c41ed5', 'NUTS'),
           ('019b6a00-0026-7b16-9310-d76838c41ed5', 'SEEDS'),
           ('019b6a00-0022-73e8-be72-c5d409d5301e', 'FRUIT'),
           ('019b6a00-0022-73e8-be72-c5d409d5301e', 'INVERTEBRATES'),
           ('019b6a00-0024-7a15-925c-f8ed1993b7bc', 'FRUIT'),
           ('019b6a00-0024-7a15-925c-f8ed1993b7bc', 'PLANTS'),
           ('019b6a00-0024-7a15-925c-f8ed1993b7bc', 'SEEDS'),
           ('019b6a00-0020-7e69-a9c7-4d0ca4217158', 'SEEDS'),
           ('019b6a00-0021-7f68-bb8d-f6d0d2592c13', 'FRUIT'),
           ('019b6a00-0021-7f68-bb8d-f6d0d2592c13', 'INVERTEBRATES'),
           ('019b6a00-0022-7766-94f5-32cb649888c9', 'INVERTEBRATES'),
           ('019b6a00-0023-7c55-98f0-d9737debff51', 'FRUIT'),
           ('019b6a00-0023-7c55-98f0-d9737debff51', 'INVERTEBRATES'),
           ('019b6a00-0027-7f36-b603-9e10218a8c20', 'FRUIT'),
           ('019b6a00-0027-7f36-b603-9e10218a8c20', 'INVERTEBRATES'),
           ('019b6a00-0027-7f36-b603-9e10218a8c20', 'NECTAR'),
           ('019b6a00-0027-7f36-b603-9e10218a8c20', 'NUTS'),
           ('019b6a00-0024-72cc-836c-cb298721ec33', 'FRUIT'),
           ('019b6a00-0024-72cc-836c-cb298721ec33', 'INVERTEBRATES'),
           ('019b6a00-0024-72cc-836c-cb298721ec33', 'NUTS'),
           ('019b6a00-0024-72cc-836c-cb298721ec33', 'SEEDS'),
           ('019b6a00-0020-7444-84fb-3ccb29fa2afe', 'AMPHIBIANS'),
           ('019b6a00-0020-7444-84fb-3ccb29fa2afe', 'BIRDS'),
           ('019b6a00-0020-7444-84fb-3ccb29fa2afe', 'INVERTEBRATES'),
           ('019b6a00-0020-7444-84fb-3ccb29fa2afe', 'MAMMALS'),
           ('019b6a00-0020-7444-84fb-3ccb29fa2afe', 'REPTILES'),
           ('019b6a00-0021-77bc-b84f-ae1faca3ec78', 'BIRDS'),
           ('019b6a00-0021-77bc-b84f-ae1faca3ec78', 'MAMMALS'),
           ('019b6a00-0021-77bc-b84f-ae1faca3ec78', 'REPTILES'),
           ('019b6a00-001e-7112-8038-8c9a3b34e55e', 'CARRION'),
           ('019b6a00-0024-7b0f-9c05-a604bb286c25', 'INVERTEBRATES'),
           ('019b6a00-0023-79d6-aa6f-2bf845b5ab81', 'FRUIT'),
           ('019b6a00-0023-79d6-aa6f-2bf845b5ab81', 'INVERTEBRATES'),
           ('019b6a00-0023-79d6-aa6f-2bf845b5ab81', 'NUTS'),
           ('019b6a00-0023-79d6-aa6f-2bf845b5ab81', 'PLANTS'),
           ('019b6a00-0023-79d6-aa6f-2bf845b5ab81', 'SEEDS'),
           ('019b6a00-0022-7467-9521-27facad22d77', 'INVERTEBRATES'),
           ('019b6a00-0022-7467-9521-27facad22d77', 'NUTS'),
           ('019b6a00-0022-7467-9521-27facad22d77', 'PLANTS'),
           ('019b6a00-0022-7467-9521-27facad22d77', 'SEEDS'),
           ('019b6a00-0027-7a76-b2db-ac0626923181', 'INVERTEBRATES'),
           ('019b6a00-0025-7327-9c8b-92420dbb94d0', 'INVERTEBRATES'),
           ('019b6a00-0025-7327-9c8b-92420dbb94d0', 'MAMMALS'),
           ('019b6a00-0025-7327-9c8b-92420dbb94d0', 'REPTILES'),
           ('019b6a00-0027-7ce5-a10d-2797a15b46ba', 'INVERTEBRATES'),
           ('019b6a00-0023-7d94-8a80-7dd89324776d', 'BIRDS'),
           ('019b6a00-0023-7d94-8a80-7dd89324776d', 'EGGS'),
           ('019b6a00-0023-7d94-8a80-7dd89324776d', 'MAMMALS'),
           ('019b6a00-0023-7d94-8a80-7dd89324776d', 'REPTILES'),
           ('019b6a00-0021-7303-b6a0-305306c11aba', 'AMPHIBIANS'),
           ('019b6a00-0021-7303-b6a0-305306c11aba', 'BIRDS'),
           ('019b6a00-0021-7303-b6a0-305306c11aba', 'INVERTEBRATES'),
           ('019b6a00-0021-7303-b6a0-305306c11aba', 'MAMMALS'),
           ('019b6a00-0021-7303-b6a0-305306c11aba', 'REPTILES'),
           ('019b6a00-001d-7742-aee2-d90d1549c81f', 'AMPHIBIANS'),
           ('019b6a00-001d-7742-aee2-d90d1549c81f', 'INVERTEBRATES'),
           ('019b6a00-0028-7784-962f-05848c8cd44d', 'AMPHIBIANS'),
           ('019b6a00-0028-7784-962f-05848c8cd44d', 'BIRDS'),
           ('019b6a00-0028-7784-962f-05848c8cd44d', 'EGGS'),
           ('019b6a00-0028-7784-962f-05848c8cd44d', 'INVERTEBRATES'),
           ('019b6a00-0028-7784-962f-05848c8cd44d', 'MAMMALS'),
           ('019b6a00-0028-7784-962f-05848c8cd44d', 'REPTILES'),
           ('019b6a00-0023-70f1-bc72-6687f124d757', 'AMPHIBIANS'),
           ('019b6a00-0023-70f1-bc72-6687f124d757', 'FISH'),
           ('019b6a00-0023-70f1-bc72-6687f124d757', 'INVERTEBRATES'),
           ('019b6a00-0021-7167-bd97-1ff19fe893df', 'AMPHIBIANS'),
           ('019b6a00-0021-7167-bd97-1ff19fe893df', 'FISH'),
           ('019b6a00-0021-7167-bd97-1ff19fe893df', 'INVERTEBRATES'),
           ('019b6a00-0021-7167-bd97-1ff19fe893df', 'PLANTS'),
           ('019b6a00-0023-7b28-9112-730959583bae', 'AMPHIBIANS'),
           ('019b6a00-0023-7b28-9112-730959583bae', 'CARRION'),
           ('019b6a00-0023-7b28-9112-730959583bae', 'FISH'),
           ('019b6a00-0023-7b28-9112-730959583bae', 'INVERTEBRATES'),
           ('019b6a00-0023-7b28-9112-730959583bae', 'PLANTS');

    INSERT INTO vertebrate_activity (id, subject_rank, subject)
    VALUES
           ('019b6a00-0021-7d63-9607-d3797ac999b2', 'SPECIES', 'calypte-anna'),
           ('019b6a00-002b-7040-845c-9be8ba33f37b', 'SPECIES', 'aphelocoma-californica'),
           ('019b6a00-0027-7ef1-b499-1c442e95a625', 'SPECIES', 'turdus-migratorius'),
           ('019b6a00-0029-70d0-b11b-f74539eef51f', 'SPECIES', 'haemorhous-mexicanus'),
           ('019b6a00-0025-7272-8e4d-445d6b37d346', 'SPECIES', 'zenaida-macroura'),
           ('019b6a00-0026-7505-acb2-759989a59959', 'SPECIES', 'mimus-polyglottos'),
           ('019b6a00-0027-7f8b-9fea-b0ca476774ec', 'SPECIES', 'sayornis-nigricans'),
           ('019b6a00-0025-7a71-9638-9191b78b59e9', 'SPECIES', 'bubo-virginianus'),
           ('019b6a00-0026-7047-a200-9ed8fddaba8e', 'SPECIES', 'buteo-jamaicensis'),
           ('019b6a00-0023-7f49-8369-50afdf4dd1b0', 'SPECIES', 'cathartes-aura'),
           ('019b6a00-0029-7182-9afa-9680b963920a', 'SPECIES', 'charadrius-vociferus'),
           ('019b6a00-0028-7b6a-aa6e-b4f7c357e1b4', 'SPECIES', 'meleagris-gallopavo'),
           ('019b6a00-0027-7ee4-b73f-c3ebd5b86c12', 'SPECIES', 'anas-platyrhynchos'),
           ('019b6a00-002c-7be6-b0b1-f5d70d229c71', 'SPECIES', 'sceloporus-occidentalis'),
           ('019b6a00-002a-73e7-a269-6ea4b6dd144d', 'SPECIES', 'elgaria-multicarinata'),
           ('019b6a00-002c-7314-8896-eb525ea7fb8f', 'SPECIES', 'plestiodon-skiltonianus'),
           ('019b6a00-0028-72b4-9fea-60ebcf4d83dc', 'SPECIES', 'pituophis-catenifer'),
           ('019b6a00-0026-70a7-94fe-d64cbe21377f', 'SPECIES', 'crotalus-oreganus'),
           ('019b6a00-0022-7abd-a562-5ad44e2cb0a6', 'SPECIES', 'contia-tenuis'),
           ('019b6a00-002d-7b2f-8fd7-d7b92972a646', 'SPECIES', 'lampropeltis-californiae'),
           ('019b6a00-0028-7ee1-990a-71206e85cfda', 'SPECIES', 'thamnophis-sirtalis'),
           ('019b6a00-0026-7551-bfad-74ffb57d234f', 'SPECIES', 'trachemys-scripta'),
           ('019b6a00-0028-7528-bc84-6fc3ad6c54c9', 'SPECIES', 'actinemys-marmorata');

    INSERT INTO vertebrate_activity_time (activity_id, time_of_day)
    VALUES
           ('019b6a00-0021-7d63-9607-d3797ac999b2', 'DAY'),
           ('019b6a00-002b-7040-845c-9be8ba33f37b', 'DAY'),
           ('019b6a00-0027-7ef1-b499-1c442e95a625', 'DAY'),
           ('019b6a00-0029-70d0-b11b-f74539eef51f', 'DAY'),
           ('019b6a00-0025-7272-8e4d-445d6b37d346', 'DAY'),
           ('019b6a00-0026-7505-acb2-759989a59959', 'DAY'),
           ('019b6a00-0027-7f8b-9fea-b0ca476774ec', 'DAY'),
           ('019b6a00-0025-7a71-9638-9191b78b59e9', 'NIGHT'),
           ('019b6a00-0025-7a71-9638-9191b78b59e9', 'TWILIGHT'),
           ('019b6a00-0026-7047-a200-9ed8fddaba8e', 'DAY'),
           ('019b6a00-0023-7f49-8369-50afdf4dd1b0', 'DAY'),
           ('019b6a00-0029-7182-9afa-9680b963920a', 'DAY'),
           ('019b6a00-0029-7182-9afa-9680b963920a', 'NIGHT'),
           ('019b6a00-0028-7b6a-aa6e-b4f7c357e1b4', 'DAY'),
           ('019b6a00-0027-7ee4-b73f-c3ebd5b86c12', 'DAY'),
           ('019b6a00-002c-7be6-b0b1-f5d70d229c71', 'DAY'),
           ('019b6a00-002a-73e7-a269-6ea4b6dd144d', 'DAY'),
           ('019b6a00-002a-73e7-a269-6ea4b6dd144d', 'NIGHT'),
           ('019b6a00-002a-73e7-a269-6ea4b6dd144d', 'TWILIGHT'),
           ('019b6a00-002c-7314-8896-eb525ea7fb8f', 'DAY'),
           ('019b6a00-0028-72b4-9fea-60ebcf4d83dc', 'DAY'),
           ('019b6a00-0028-72b4-9fea-60ebcf4d83dc', 'NIGHT'),
           ('019b6a00-0026-70a7-94fe-d64cbe21377f', 'DAY'),
           ('019b6a00-0026-70a7-94fe-d64cbe21377f', 'NIGHT'),
           ('019b6a00-0026-70a7-94fe-d64cbe21377f', 'TWILIGHT'),
           ('019b6a00-0022-7abd-a562-5ad44e2cb0a6', 'DAY'),
           ('019b6a00-002d-7b2f-8fd7-d7b92972a646', 'DAY'),
           ('019b6a00-002d-7b2f-8fd7-d7b92972a646', 'NIGHT'),
           ('019b6a00-002d-7b2f-8fd7-d7b92972a646', 'TWILIGHT'),
           ('019b6a00-0028-7ee1-990a-71206e85cfda', 'DAY'),
           ('019b6a00-0026-7551-bfad-74ffb57d234f', 'DAY'),
           ('019b6a00-0028-7528-bc84-6fc3ad6c54c9', 'DAY');

    INSERT INTO bird_nesting (id, subject_rank, subject, nest, chicks)
    VALUES
           ('019b6a00-0019-77ae-afa4-442950f7ac7a', 'SPECIES', 'calypte-anna', 'CUP', 'HELPLESS'),
           ('019b6a00-0023-7e34-a0f0-4263eccf0756', 'SPECIES', 'aphelocoma-californica', 'CUP', 'HELPLESS'),
           ('019b6a00-001f-700b-99f7-8ff78a32dd3e', 'SPECIES', 'turdus-migratorius', 'CUP', 'HELPLESS'),
           ('019b6a00-0021-728d-a390-69a79363d339', 'SPECIES', 'haemorhous-mexicanus', 'CUP', 'HELPLESS'),
           ('019b6a00-001d-746c-b389-839a044bf9d0', 'SPECIES', 'zenaida-macroura', 'PLATFORM', 'HELPLESS'),
           ('019b6a00-001e-70c3-9c9e-e1dbc0196da5', 'SPECIES', 'mimus-polyglottos', 'CUP', 'HELPLESS'),
           ('019b6a00-001f-795e-8bf4-492a78fc8df4', 'SPECIES', 'sayornis-nigricans', 'CUP', 'HELPLESS'),
           ('019b6a00-0020-72c0-9a8e-3bad21b98f43', 'SPECIES', 'dryobates-nuttallii', 'CAVITY', 'HELPLESS'),
           ('019b6a00-0024-76d6-80d4-2721caba1308', 'SPECIES', 'melanerpes-formicivorus', 'CAVITY', 'HELPLESS'),
           ('019b6a00-0021-7d65-a1c4-7453937d81c5', 'SPECIES', 'nucifraga-columbiana', 'CUP', 'HELPLESS'),
           ('019b6a00-001d-72ff-a3c0-44a738799a2d', 'SPECIES', 'bubo-virginianus', 'BORROWED', 'HELPLESS'),
           ('019b6a00-001e-7e0c-b443-262400ca3597', 'SPECIES', 'buteo-jamaicensis', 'CUP', 'HELPLESS'),
           ('019b6a00-001b-78e9-a292-dff4d9f05466', 'SPECIES', 'cathartes-aura', 'NONE', 'HELPLESS'),
           ('019b6a00-0021-7785-a32a-e544a96f2ab9', 'SPECIES', 'charadrius-vociferus', 'GROUND', 'UP_AND_RUNNING'),
           ('019b6a00-0020-7412-b69e-3f9dfb3370a5', 'SPECIES', 'meleagris-gallopavo', 'GROUND', 'UP_AND_RUNNING'),
           ('019b6a00-001f-723a-b18a-8bbc343f8c1a', 'SPECIES', 'anas-platyrhynchos', 'GROUND', 'UP_AND_RUNNING');

    INSERT INTO reptile_venom (id, subject_rank, subject, status, advice)
    VALUES
           ('019b6a00-000e-778c-b91c-e05466a35a82', 'FAMILY', 'viperidae', 'DANGEROUS', 'Stop, stay well back and let the snake move away. Never touch it, even if it looks dead. Tell a grown-up. If someone is bitten, call 911 at once, even if they feel fine. Help them stay calm, and take off rings, watches and anything tight before the bite swells. Do not cut the bite, suck it, tie anything around it or put ice on it.'),
           ('019b6a00-001c-7ef1-aaa7-a9533bb611c9', 'SPECIES', 'sceloporus-occidentalis', 'NOT_VENOMOUS', NULL),
           ('019b6a00-001a-7678-81e9-4df58b99e06f', 'SPECIES', 'elgaria-multicarinata', 'NOT_VENOMOUS', NULL),
           ('019b6a00-001c-7292-a791-cd6362e75a69', 'SPECIES', 'plestiodon-skiltonianus', 'NOT_VENOMOUS', NULL),
           ('019b6a00-0018-787b-8596-6e22748da287', 'SPECIES', 'pituophis-catenifer', 'NOT_VENOMOUS', NULL),
           ('019b6a00-0016-72a8-b8b0-5bb853c83f67', 'SPECIES', 'crotalus-oreganus', 'DANGEROUS', 'Stop, stay well back and let the snake move away. Never touch it, even if it looks dead. Tell a grown-up. If someone is bitten, call 911 at once, even if they feel fine. Help them stay calm, and take off rings, watches and anything tight before the bite swells. Do not cut the bite, suck it, tie anything around it or put ice on it.'),
           ('019b6a00-001d-7048-a42e-d5b3a8e58079', 'SPECIES', 'lampropeltis-californiae', 'NOT_VENOMOUS', NULL),
           ('019b6a00-0018-7235-b756-350f67c50eab', 'SPECIES', 'thamnophis-sirtalis', 'MILD', NULL),
           ('019b6a00-0016-7b66-906f-d66ab87699a2', 'SPECIES', 'trachemys-scripta', 'NOT_VENOMOUS', NULL),
           ('019b6a00-0018-7e14-975a-f8fc5c3ef5af', 'SPECIES', 'actinemys-marmorata', 'NOT_VENOMOUS', NULL);

    INSERT INTO reptile_birth (id, subject_rank, subject, mode)
    VALUES
           ('019b6a00-0025-7575-8508-3dce7799e154', 'SPECIES', 'sceloporus-occidentalis', 'EGGS'),
           ('019b6a00-0023-7e34-aa0c-d1210e4fb2ce', 'SPECIES', 'elgaria-multicarinata', 'EGGS'),
           ('019b6a00-0025-7c9e-9e60-0013f82d0040', 'SPECIES', 'plestiodon-skiltonianus', 'EGGS'),
           ('019b6a00-0021-76d5-99f3-3b97c8f149f7', 'SPECIES', 'pituophis-catenifer', 'EGGS'),
           ('019b6a00-001f-7cd0-9980-8b52eec015b6', 'SPECIES', 'crotalus-oreganus', 'LIVE_YOUNG'),
           ('019b6a00-001b-7487-aa15-8b22c215955f', 'SPECIES', 'contia-tenuis', 'EGGS'),
           ('019b6a00-0026-7d99-bb57-388a44ce5c0e', 'SPECIES', 'lampropeltis-californiae', 'EGGS'),
           ('019b6a00-0021-77a9-b7f3-c5fbdb7added', 'SPECIES', 'thamnophis-sirtalis', 'LIVE_YOUNG'),
           ('019b6a00-001f-754f-8271-f2d2230f96fd', 'SPECIES', 'trachemys-scripta', 'EGGS'),
           ('019b6a00-0021-7be5-9bee-6d8db65cdf40', 'SPECIES', 'actinemys-marmorata', 'EGGS');

    INSERT INTO citation (name, kind, title, author, year, authority_source_id, authority_source_display_name, authority_url)
    VALUES
           ('animal-diversity-web-apodiformes', 'ONLINE_SOURCE', 'Apodiformes — Animal Diversity Web', NULL, NULL, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Apodiformes/'),
           ('animal-diversity-web-passeriformes', 'ONLINE_SOURCE', 'Passeriformes — Animal Diversity Web', NULL, NULL, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Passeriformes/'),
           ('animal-diversity-web-columbiformes', 'ONLINE_SOURCE', 'Columbiformes — Animal Diversity Web', NULL, NULL, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Columbiformes/'),
           ('animal-diversity-web-piciformes', 'ONLINE_SOURCE', 'Piciformes — Animal Diversity Web', NULL, NULL, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Piciformes/'),
           ('animal-diversity-web-strigiformes', 'ONLINE_SOURCE', 'Strigiformes — Animal Diversity Web', NULL, NULL, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Strigiformes/'),
           ('wikipedia-accipitriformes', 'ONLINE_SOURCE', 'Accipitriformes — Wikipedia', NULL, NULL, 'wikipedia', 'Wikipedia', 'https://en.wikipedia.org/wiki/Accipitriformes'),
           ('animal-diversity-web-charadriiformes', 'ONLINE_SOURCE', 'Charadriiformes — Animal Diversity Web', NULL, NULL, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Charadriiformes/'),
           ('animal-diversity-web-galliformes', 'ONLINE_SOURCE', 'Galliformes — Animal Diversity Web', NULL, NULL, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Galliformes/'),
           ('animal-diversity-web-anseriformes', 'ONLINE_SOURCE', 'Anseriformes — Animal Diversity Web', NULL, NULL, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Anseriformes/'),
           ('eol-squamata-1704', 'ONLINE_SOURCE', 'Squamata — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/1704'),
           ('eol-testudines-52570439', 'ONLINE_SOURCE', 'Testudines — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/52570439'),
           ('eol-trochilidae-8021', 'ONLINE_SOURCE', 'Trochilidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/8021'),
           ('eol-corvidae-7557', 'ONLINE_SOURCE', 'Corvidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/7557'),
           ('eol-turdidae-1603', 'ONLINE_SOURCE', 'Turdidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/1603'),
           ('eol-fringillidae-7548', 'ONLINE_SOURCE', 'Fringillidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/7548'),
           ('eol-columbidae-7978', 'ONLINE_SOURCE', 'Columbidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/7978'),
           ('eol-mimidae-7535', 'ONLINE_SOURCE', 'Mimidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/7535'),
           ('eol-tyrannidae-1601', 'ONLINE_SOURCE', 'Tyrannidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/1601'),
           ('eol-picidae-1595', 'ONLINE_SOURCE', 'Picidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/1595'),
           ('eol-strigidae-8660', 'ONLINE_SOURCE', 'Strigidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/8660'),
           ('eol-accipitridae-8016', 'ONLINE_SOURCE', 'Accipitridae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/8016'),
           ('eol-cathartidae-2922049', 'ONLINE_SOURCE', 'Cathartidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/2922049'),
           ('eol-charadriidae-8011', 'ONLINE_SOURCE', 'Charadriidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/8011'),
           ('eol-phasianidae-7591', 'ONLINE_SOURCE', 'Phasianidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/7591'),
           ('eol-anatidae-8027', 'ONLINE_SOURCE', 'Anatidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/8027'),
           ('eol-phrynosomatidae-8105', 'ONLINE_SOURCE', 'Phrynosomatidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/8105'),
           ('eol-anguidae-1731', 'ONLINE_SOURCE', 'Anguidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/1731'),
           ('eol-scincidae-8109', 'ONLINE_SOURCE', 'Scincidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/8109'),
           ('eol-colubridae-1722', 'ONLINE_SOURCE', 'Colubridae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/1722'),
           ('eol-viperidae-8116', 'ONLINE_SOURCE', 'Viperidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/8116'),
           ('eol-emydidae-8127', 'ONLINE_SOURCE', 'Emydidae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/8127'),
           ('eol-calypte-45509650', 'ONLINE_SOURCE', 'Calypte — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45509650'),
           ('eol-aphelocoma-45509982', 'ONLINE_SOURCE', 'Aphelocoma — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45509982'),
           ('eol-turdus-45510214', 'ONLINE_SOURCE', 'Turdus — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510214'),
           ('eol-haemorhous-45510332', 'ONLINE_SOURCE', 'Haemorhous — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510332'),
           ('eol-zenaida-45509401', 'ONLINE_SOURCE', 'Zenaida — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45509401'),
           ('eol-mimus-45510148', 'ONLINE_SOURCE', 'Mimus — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510148'),
           ('eol-sayornis-45510885', 'ONLINE_SOURCE', 'Sayornis — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510885'),
           ('eol-dryobates-4425423', 'ONLINE_SOURCE', 'Dryobates — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/4425423'),
           ('eol-melanerpes-45509722', 'ONLINE_SOURCE', 'Melanerpes — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45509722'),
           ('eol-nucifraga-45509997', 'ONLINE_SOURCE', 'Nucifraga — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45509997'),
           ('eol-bubo-45510726', 'ONLINE_SOURCE', 'Bubo — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510726'),
           ('eol-buteo-45511418', 'ONLINE_SOURCE', 'Buteo — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45511418'),
           ('eol-cathartes-45511375', 'ONLINE_SOURCE', 'Cathartes — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45511375'),
           ('eol-charadrius-45509154', 'ONLINE_SOURCE', 'Charadrius — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45509154'),
           ('eol-meleagris-45510618', 'ONLINE_SOURCE', 'Meleagris — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510618'),
           ('eol-anas-45510553', 'ONLINE_SOURCE', 'Anas — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510553'),
           ('eol-sceloporus-19576', 'ONLINE_SOURCE', 'Sceloporus — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/19576'),
           ('eol-elgaria-35993', 'ONLINE_SOURCE', 'Elgaria — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/35993'),
           ('eol-plestiodon-35582', 'ONLINE_SOURCE', 'Plestiodon — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/35582'),
           ('eol-pituophis-35537', 'ONLINE_SOURCE', 'Pituophis — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/35537'),
           ('eol-crotalus-15711', 'ONLINE_SOURCE', 'Crotalus — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/15711'),
           ('eol-contia-35661', 'ONLINE_SOURCE', 'Contia — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/35661'),
           ('eol-lampropeltis-17021', 'ONLINE_SOURCE', 'Lampropeltis — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/17021'),
           ('eol-thamnophis-32426', 'ONLINE_SOURCE', 'Thamnophis — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/32426'),
           ('eol-trachemys-14535', 'ONLINE_SOURCE', 'Trachemys — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/14535'),
           ('eol-actinemys-2815685', 'ONLINE_SOURCE', 'Actinemys — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/2815685'),
           ('eol-calypte-anna-45509651', 'ONLINE_SOURCE', 'Calypte anna — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45509651'),
           ('animal-diversity-web-calypte-anna', 'ONLINE_SOURCE', 'Calypte anna — Animal Diversity Web', 'Abigail Lobas', 2001, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Calypte_anna/'),
           ('audubon-annas-hummingbird', 'ONLINE_SOURCE', 'Anna''s Hummingbird — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/annas-hummingbird'),
           ('eol-aphelocoma-californica-45509986', 'ONLINE_SOURCE', 'Aphelocoma californica — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45509986'),
           ('animal-diversity-web-aphelocoma-californica', 'ONLINE_SOURCE', 'Aphelocoma californica — Animal Diversity Web', 'Jimmy Scott', 2014, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Aphelocoma_californica/'),
           ('audubon-california-scrub-jay', 'ONLINE_SOURCE', 'California Scrub-Jay — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/california-scrub-jay'),
           ('eol-turdus-migratorius-45510233', 'ONLINE_SOURCE', 'Turdus migratorius — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510233'),
           ('animal-diversity-web-turdus-migratorius', 'ONLINE_SOURCE', 'Turdus migratorius — Animal Diversity Web', 'Tanya Dewey and Candice Middlebrook', 2001, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Turdus_migratorius/'),
           ('audubon-american-robin', 'ONLINE_SOURCE', 'American Robin — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/american-robin'),
           ('eol-haemorhous-mexicanus-45510335', 'ONLINE_SOURCE', 'Haemorhous mexicanus — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510335'),
           ('animal-diversity-web-carpodacus-mexicanus', 'ONLINE_SOURCE', 'Carpodacus mexicanus — Animal Diversity Web', 'Tanya Dewey, Kari Kirschbaum and Janice Pappas', 2002, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Carpodacus_mexicanus/'),
           ('audubon-house-finch', 'ONLINE_SOURCE', 'House Finch — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/house-finch'),
           ('birds-of-stanford-house-finch', 'ONLINE_SOURCE', 'House Finch — Birds of Stanford', 'Paul Ehrlich, David Dobkin and Darryl Wheye', 1988, 'birds-of-stanford', 'Birds of Stanford', 'https://web.stanford.edu/group/stanfordbirds/text/species/House_Finch.html'),
           ('eol-zenaida-macroura-45509402', 'ONLINE_SOURCE', 'Zenaida macroura — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45509402'),
           ('animal-diversity-web-zenaida-macroura', 'ONLINE_SOURCE', 'Zenaida macroura — Animal Diversity Web', 'Ann Emiley and Tanya Dewey', NULL, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Zenaida_macroura/'),
           ('audubon-mourning-dove', 'ONLINE_SOURCE', 'Mourning Dove — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/mourning-dove'),
           ('eol-mimus-polyglottos-45510149', 'ONLINE_SOURCE', 'Mimus polyglottos — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510149'),
           ('animal-diversity-web-mimus-polyglottos', 'ONLINE_SOURCE', 'Mimus polyglottos — Animal Diversity Web', 'Eve Breitmeyer', 2004, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Mimus_polyglottos/'),
           ('audubon-northern-mockingbird', 'ONLINE_SOURCE', 'Northern Mockingbird — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/northern-mockingbird'),
           ('eol-sayornis-nigricans-45510887', 'ONLINE_SOURCE', 'Sayornis nigricans — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510887'),
           ('audubon-black-phoebe', 'ONLINE_SOURCE', 'Black Phoebe — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/black-phoebe'),
           ('birds-of-stanford-black-phoebe', 'ONLINE_SOURCE', 'Black Phoebe — Birds of Stanford', 'Paul Ehrlich, David Dobkin and Darryl Wheye', 1988, 'birds-of-stanford', 'Birds of Stanford', 'https://web.stanford.edu/group/stanfordbirds/text/species/Black_Phoebe.html'),
           ('american-bird-conservancy-black-phoebe', 'ONLINE_SOURCE', 'Black Phoebe — American Bird Conservancy', NULL, NULL, 'american-bird-conservancy', 'American Bird Conservancy', 'https://abcbirds.org/birds/black-phoebe/'),
           ('eol-dryobates-nuttallii-912560', 'ONLINE_SOURCE', 'Dryobates nuttallii — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/912560'),
           ('audubon-nuttalls-woodpecker', 'ONLINE_SOURCE', 'Nuttall''s Woodpecker — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/nuttalls-woodpecker'),
           ('birds-of-stanford-nuttalls-woodpecker', 'ONLINE_SOURCE', 'Nuttall''s Woodpecker — Birds of Stanford', 'Paul Ehrlich, David Dobkin and Darryl Wheye', 1988, 'birds-of-stanford', 'Birds of Stanford', 'https://web.stanford.edu/group/stanfordbirds/text/species/Nuttall''s_Woodpecker.html'),
           ('eol-melanerpes-formicivorus-45509727', 'ONLINE_SOURCE', 'Melanerpes formicivorus — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45509727'),
           ('animal-diversity-web-melanerpes-formicivorus-acorn-woodpecker', 'ONLINE_SOURCE', 'Melanerpes formicivorus (acorn woodpecker) — Animal Diversity Web', 'Marie S. Harris', 2002, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Melanerpes_formicivorus/'),
           ('audubon-acorn-woodpecker', 'ONLINE_SOURCE', 'Acorn Woodpecker — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/acorn-woodpecker'),
           ('eol-nucifraga-columbiana-45509998', 'ONLINE_SOURCE', 'Nucifraga columbiana — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45509998'),
           ('animal-diversity-web-nucifraga-columbiana-clarks-nutcracker', 'ONLINE_SOURCE', 'Nucifraga columbiana (Clark''s nutcracker) — Animal Diversity Web', 'Mary Taylor', 2002, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Nucifraga_columbiana/'),
           ('audubon-clarks-nutcracker', 'ONLINE_SOURCE', 'Clark''s Nutcracker — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/clarks-nutcracker'),
           ('eol-bubo-virginianus-45510728', 'ONLINE_SOURCE', 'Bubo virginianus — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510728'),
           ('animal-diversity-web-bubo-virginianus-great-horned-owl', 'ONLINE_SOURCE', 'Bubo virginianus (great horned owl) — Animal Diversity Web', 'Drew Dietrich', 2013, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Bubo_virginianus/'),
           ('audubon-great-horned-owl', 'ONLINE_SOURCE', 'Great Horned Owl — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/great-horned-owl'),
           ('eol-buteo-jamaicensis-45511426', 'ONLINE_SOURCE', 'Buteo jamaicensis — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45511426'),
           ('animal-diversity-web-buteo-jamaicensis-red-tailed-hawk', 'ONLINE_SOURCE', 'Buteo jamaicensis (red-tailed hawk) — Animal Diversity Web', 'Tanya Dewey and Delena Arnold', 2002, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Buteo_jamaicensis/'),
           ('audubon-red-tailed-hawk', 'ONLINE_SOURCE', 'Red-tailed Hawk — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/red-tailed-hawk'),
           ('eol-cathartes-aura-45511376', 'ONLINE_SOURCE', 'Cathartes aura — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45511376'),
           ('animal-diversity-web-cathartes-aura-turkey-vulture', 'ONLINE_SOURCE', 'Cathartes aura (turkey vulture) — Animal Diversity Web', 'Adam Farmer', 2008, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Cathartes_aura/'),
           ('audubon-turkey-vulture', 'ONLINE_SOURCE', 'Turkey Vulture — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/turkey-vulture'),
           ('eol-charadrius-vociferus-45509159', 'ONLINE_SOURCE', 'Charadrius vociferus — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45509159'),
           ('animal-diversity-web-charadrius-vociferus-killdeer', 'ONLINE_SOURCE', 'Charadrius vociferus (killdeer) — Animal Diversity Web', 'Tanya Dewey and Hugh Chung', 2001, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Charadrius_vociferus/'),
           ('audubon-killdeer', 'ONLINE_SOURCE', 'Killdeer — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/killdeer'),
           ('eol-meleagris-gallopavo-45510619', 'ONLINE_SOURCE', 'Meleagris gallopavo — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510619'),
           ('animal-diversity-web-meleagris-gallopavo-wild-turkey', 'ONLINE_SOURCE', 'Meleagris gallopavo (wild turkey) — Animal Diversity Web', 'Kari Kirschbaum and Jason McCullough', 2001, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Meleagris_gallopavo/'),
           ('audubon-wild-turkey', 'ONLINE_SOURCE', 'Wild Turkey — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/wild-turkey'),
           ('eol-anas-platyrhynchos-45510559', 'ONLINE_SOURCE', 'Anas platyrhynchos — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/45510559'),
           ('animal-diversity-web-anas-platyrhynchos-mallard', 'ONLINE_SOURCE', 'Anas platyrhynchos (mallard) — Animal Diversity Web', 'Dave Rogers', 2001, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Anas_platyrhynchos/'),
           ('audubon-mallard', 'ONLINE_SOURCE', 'Mallard — Audubon Field Guide', 'Kenn Kaufman, National Audubon Society', 1996, 'audubon', 'Audubon Field Guide', 'https://www.audubon.org/field-guide/bird/mallard'),
           ('biokids-anas-platyrhynchos-mallard', 'ONLINE_SOURCE', 'Anas platyrhynchos, mallard — BioKIDS', 'University of Michigan (BioKIDS / Animal Diversity Web)', NULL, 'biokids', 'BioKIDS', 'https://biokids.umich.edu/critters/Anas_platyrhynchos'),
           ('pa-game-commission-mallard-ducks', 'ONLINE_SOURCE', 'Mallard Ducks — Pennsylvania Game Commission', NULL, NULL, 'pa-game-commission', 'Pennsylvania Game Commission', 'https://www.pa.gov/agencies/pgc/wildlife/discover-pa-wildlife/mallard-ducks'),
           ('eol-sceloporus-occidentalis-790717', 'ONLINE_SOURCE', 'Sceloporus occidentalis — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/790717'),
           ('californiaherps-great-basin-fence-lizard-sceloporus-occidentalis-longipes', 'ONLINE_SOURCE', 'Great Basin Fence Lizard - Sceloporus occidentalis longipes — CaliforniaHerps', NULL, NULL, 'californiaherps', 'CaliforniaHerps', 'https://californiaherps.com/lizards/pages/s.o.longipes.html'),
           ('uc-ipm-lizards', 'ONLINE_SOURCE', 'Lizards — UC Statewide IPM Program', 'B. D. Todd, UC Davis; UC Statewide IPM Program', 2014, 'uc-ipm', 'UC Statewide IPM Program', 'https://ipm.ucanr.edu/home-and-landscape/lizards'),
           ('eol-elgaria-multicarinata-794874', 'ONLINE_SOURCE', 'Elgaria multicarinata — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/794874'),
           ('californiaherps-southern-alligator-lizard-elgaria-multicarinata', 'ONLINE_SOURCE', 'Southern Alligator Lizard - Elgaria multicarinata — CaliforniaHerps', NULL, NULL, 'californiaherps', 'CaliforniaHerps', 'https://californiaherps.com/lizards/pages/e.multicarinata.html'),
           ('city-of-san-diego-southern-california-wildlife-native-reptiles-rattlesnakes', 'ONLINE_SOURCE', 'Southern California Wildlife - Native Reptiles & Rattlesnakes — City of San Diego', 'John F. Taylor; City of San Diego Parks and Recreation Department', 2023, 'city-of-san-diego', 'City of San Diego', 'https://www.sandiego.gov/sites/default/files/native_reptile_and_rattlesnake_awareness.pdf'),
           ('pmc-functional-and-structural-diversification-of-the-anguimorpha-lizard-venom-system', 'ONLINE_SOURCE', 'Functional and Structural Diversification of the Anguimorpha Lizard Venom System — PubMed Central', 'B. G. Fry et al.', 2010, 'pmc', 'PubMed Central', 'https://pmc.ncbi.nlm.nih.gov/articles/PMC2984233'),
           ('eol-plestiodon-skiltonianus-47048070', 'ONLINE_SOURCE', 'Plestiodon skiltonianus — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/47048070'),
           ('californiaherps-northwestern-skink-plestiodon-skiltonianus-skiltonianus', 'ONLINE_SOURCE', 'Northwestern Skink - Plestiodon skiltonianus skiltonianus — CaliforniaHerps', NULL, NULL, 'californiaherps', 'CaliforniaHerps', 'https://californiaherps.com/lizards/pages/p.s.skiltonianus.html'),
           ('missouri-conservation-a-guide-to-missouris-lizards', 'ONLINE_SOURCE', 'A Guide to Missouri''s Lizards — Missouri Department of Conservation', NULL, 2023, 'missouri-conservation', 'Missouri Department of Conservation', 'https://mdc.mo.gov/sites/default/files/2023-04/E00213%20A%20Guide%20to%20Missouri''s%20Lizards.pdf'),
           ('eol-pituophis-catenifer-47046707', 'ONLINE_SOURCE', 'Pituophis catenifer — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/47046707'),
           ('animal-diversity-web-pituophis-catenifer-gopher-snake', 'ONLINE_SOURCE', 'Pituophis catenifer (Gopher Snake) — Animal Diversity Web', 'Josh Albert', 2008, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Pituophis_catenifer/'),
           ('cdfw-rattlesnake', 'ONLINE_SOURCE', 'Rattlesnake — California Department of Fish and Wildlife', NULL, NULL, 'cdfw', 'California Department of Fish and Wildlife', 'https://wildlife.ca.gov/Conservation/Reptiles/Rattlesnake'),
           ('californiaherps-pacific-gophersnake-pituophis-catenifer-catenifer', 'ONLINE_SOURCE', 'Pacific Gophersnake - Pituophis catenifer catenifer — CaliforniaHerps', NULL, NULL, 'californiaherps', 'CaliforniaHerps', 'https://californiaherps.com/snakes/pages/p.c.catenifer.html'),
           ('eol-crotalus-oreganus-289213', 'ONLINE_SOURCE', 'Crotalus oreganus — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/289213'),
           ('californiaherps-northern-pacific-rattlesnake-crotalus-oreganus-oreganus', 'ONLINE_SOURCE', 'Northern Pacific Rattlesnake - Crotalus oreganus oreganus — CaliforniaHerps', NULL, NULL, 'californiaherps', 'CaliforniaHerps', 'https://californiaherps.com/snakes/pages/c.o.oreganus.html'),
           ('california-poison-control-rattlesnakes', 'ONLINE_SOURCE', 'Rattlesnakes — California Poison Control System', NULL, NULL, 'california-poison-control', 'California Poison Control System', 'https://calpoison.org/node/1601'),
           ('cdc-venomous-snakes-at-work', 'ONLINE_SOURCE', 'Venomous Snakes at Work — Centers for Disease Control and Prevention', 'CDC / NIOSH', NULL, 'cdc', 'Centers for Disease Control and Prevention', 'https://www.cdc.gov/niosh/outdoor-workers/about/venomous-snakes.html'),
           ('eol-contia-tenuis-454890', 'ONLINE_SOURCE', 'Contia tenuis — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/454890'),
           ('animal-diversity-web-contia-tenuis-sharptail-snake', 'ONLINE_SOURCE', 'Contia tenuis (Sharptail Snake) — Animal Diversity Web', 'Jared Rider', NULL, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Contia_tenuis/'),
           ('californiaherps-common-sharp-tailed-snake-contia-tenuis', 'ONLINE_SOURCE', 'Common Sharp-tailed Snake - Contia tenuis — CaliforniaHerps', NULL, NULL, 'californiaherps', 'CaliforniaHerps', 'https://californiaherps.com/snakes/pages/c.tenuis.html'),
           ('burke-museum-sharp-tailed-snake', 'ONLINE_SOURCE', 'Sharp-tailed Snake — Burke Museum', NULL, NULL, 'burke-museum', 'Burke Museum', 'https://www.burkemuseum.org/collections-and-research/biology/herpetology/amphibians-reptiles-washington/sharp-tailed-snake'),
           ('eol-lampropeltis-californiae-1280648', 'ONLINE_SOURCE', 'Lampropeltis californiae — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/1280648'),
           ('californiaherps-california-kingsnake-lampropeltis-californiae', 'ONLINE_SOURCE', 'California Kingsnake - Lampropeltis californiae — CaliforniaHerps', NULL, NULL, 'californiaherps', 'CaliforniaHerps', 'https://californiaherps.com/snakes/pages/l.californiae.html'),
           ('colorado-parks-and-wildlife-california-kingsnake', 'ONLINE_SOURCE', 'California Kingsnake — Colorado Parks and Wildlife', NULL, NULL, 'colorado-parks-and-wildlife', 'Colorado Parks and Wildlife', 'https://cpw.state.co.us/species/california-kingsnake'),
           ('la-zoo-california-kingsnake', 'ONLINE_SOURCE', 'California Kingsnake — Los Angeles Zoo', NULL, NULL, 'la-zoo', 'Los Angeles Zoo', 'https://lazoo.org/explore-your-zoo/our-animals/reptiles/california-kingsnake/'),
           ('msd-manual-snakebites', 'ONLINE_SOURCE', 'Snakebites — MSD Manual', 'Robert A. Barish and Thomas Arnold', NULL, 'msd-manual', 'MSD Manual', 'https://www.msdmanuals.com/professional/injuries-poisoning/bites-and-stings/snakebites'),
           ('eol-thamnophis-sirtalis-1055202', 'ONLINE_SOURCE', 'Thamnophis sirtalis — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/1055202'),
           ('californiaherps-california-red-sided-gartersnake-thamnophis-sirtalis-infernalis', 'ONLINE_SOURCE', 'California Red-sided Gartersnake - Thamnophis sirtalis infernalis — CaliforniaHerps', NULL, NULL, 'californiaherps', 'CaliforniaHerps', 'https://californiaherps.com/snakes/pages/t.s.infernalis.html'),
           ('tennessee-poison-center-are-garter-snakes-venomous', 'ONLINE_SOURCE', 'Are garter snakes venomous? — Tennessee Poison Center', 'Saralyn R. Williams, Tennessee Poison Center, Vanderbilt University Medical Center', 2009, 'tennessee-poison-center', 'Tennessee Poison Center', 'https://vumc.org/poison-control/node/583'),
           ('animal-diversity-web-thamnophis-sirtalis-common-garter-snake', 'ONLINE_SOURCE', 'Thamnophis sirtalis (Common Garter Snake) — Animal Diversity Web', 'Ryan Zimmerman', NULL, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Thamnophis_sirtalis/'),
           ('bc-environment-sharp-tailed-snake-identification-guide', 'ONLINE_SOURCE', 'Sharp-tailed Snake Identification Guide — BC Ministry of Environment', NULL, 2006, 'bc-environment', 'BC Ministry of Environment', 'https://www.env.gov.bc.ca/wld/documents/shtsnake_IDguide_web.pdf'),
           ('eol-trachemys-scripta-52570494', 'ONLINE_SOURCE', 'Trachemys scripta — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/52570494'),
           ('animal-diversity-web-trachemys-scripta-pond-slider', 'ONLINE_SOURCE', 'Trachemys scripta (Pond Slider) — Animal Diversity Web', 'Kelly Armentrout and Cari Mcgregor', 2019, 'animal-diversity-web', 'Animal Diversity Web', 'https://animaldiversity.org/accounts/Trachemys_scripta/'),
           ('californiaherps-red-eared-slider-trachemys-scripta-elegans', 'ONLINE_SOURCE', 'Red-eared Slider - Trachemys scripta elegans — CaliforniaHerps', NULL, NULL, 'californiaherps', 'CaliforniaHerps', 'https://californiaherps.com/turtles/pages/t.s.elegans.html'),
           ('turtle-conservation-society-are-there-any-poisonous-turtles', 'ONLINE_SOURCE', 'Are there any poisonous turtles? — Turtle Conservation Society of Malaysia', 'Chan Eng Heng, Turtle Conservation Society of Malaysia', 2020, 'turtle-conservation-society', 'Turtle Conservation Society of Malaysia', 'https://www.turtleconservationsociety.org.my/are-there-any-poisonous-turtles/'),
           ('eol-actinemys-marmorata-52231874', 'ONLINE_SOURCE', 'Actinemys marmorata — Encyclopedia of Life', NULL, NULL, 'eol', 'Encyclopedia of Life', 'https://eol.org/pages/52231874'),
           ('californiaherps-northwestern-pond-turtle-actinemys-marmorata', 'ONLINE_SOURCE', 'Northwestern Pond Turtle - Actinemys marmorata — CaliforniaHerps', NULL, NULL, 'californiaherps', 'CaliforniaHerps', 'https://californiaherps.com/turtles/pages/a.marmorata.html'),
           ('national-park-service-northwestern-pond-turtle', 'ONLINE_SOURCE', 'Northwestern Pond Turtle — National Park Service', 'Sonya Daw, National Park Service, Klamath Inventory & Monitoring Network', NULL, 'national-park-service', 'National Park Service', 'https://www.nps.gov/articles/000/northwestern-pond-turtle.htm'),
           ('biokids-viperidae-vipers', 'ONLINE_SOURCE', 'Viperidae (vipers) — BioKIDS', 'BioKIDS / Animal Diversity Web, University of Michigan', NULL, 'biokids', 'BioKIDS', 'https://biokids.umich.edu/critters/Viperidae'),
           ('pmc-managing-snakebite', 'ONLINE_SOURCE', 'Managing snakebite — PubMed Central', 'Ravikar Ralph, Mohammad Abul Faiz, Sanjib Kumar Sharma, Isabela Ribeiro, François Chappuis (BMJ)', 2022, 'pmc', 'PubMed Central', 'https://pmc.ncbi.nlm.nih.gov/articles/PMC9278408'),
           ('doi-energetics-lifestyle-and-reproduction-in-birds', 'ONLINE_SOURCE', 'Energetics, lifestyle, and reproduction in birds', 'Sibly, Witt, Wright, Venditti, Jetz & Brown', 2012, 'doi', 'Digital Object Identifier', 'https://doi.org/10.1073/pnas.1206512109');

    INSERT INTO citation_association (id, citation_id, subject_domain, subject_rank, subject_name, note)
    SELECT v.id::uuid, c.id, 'vertebrates', v.subject_rank, v.subject_name, v.note
    FROM (VALUES
           ('019b6a00-0036-7a88-9d76-2a431682128d', 'animal-diversity-web-apodiformes', 'ORDER', 'apodiformes', 'Its name and its place on the tree'),
           ('019b6a00-003a-7652-a83e-bb343468f1c2', 'animal-diversity-web-passeriformes', 'ORDER', 'passeriformes', 'Its name and its place on the tree'),
           ('019b6a00-003a-7ad3-9597-1209a16d9b5a', 'animal-diversity-web-columbiformes', 'ORDER', 'columbiformes', 'Its name and its place on the tree'),
           ('019b6a00-0034-730d-b5ef-9d8daae97900', 'animal-diversity-web-piciformes', 'ORDER', 'piciformes', 'Its name and its place on the tree'),
           ('019b6a00-0038-720c-9371-65c5aa04599b', 'animal-diversity-web-strigiformes', 'ORDER', 'strigiformes', 'Its name and its place on the tree'),
           ('019b6a00-0033-76e8-8be7-d88f654e0868', 'wikipedia-accipitriformes', 'ORDER', 'accipitriformes', 'Its name and its place on the tree'),
           ('019b6a00-003e-71db-bd13-21343f53cfc6', 'animal-diversity-web-charadriiformes', 'ORDER', 'charadriiformes', 'Its name and its place on the tree'),
           ('019b6a00-0036-7114-93ff-3a7f1225d834', 'animal-diversity-web-galliformes', 'ORDER', 'galliformes', 'Its name and its place on the tree'),
           ('019b6a00-0038-7faf-b764-ac79f6e064a3', 'animal-diversity-web-anseriformes', 'ORDER', 'anseriformes', 'Its name and its place on the tree'),
           ('019b6a00-0024-753c-a5a5-9e737b2a3046', 'eol-squamata-1704', 'ORDER', 'squamata', 'Its name and its place on the tree'),
           ('019b6a00-002c-7be9-a942-9c06c947afe7', 'eol-testudines-52570439', 'ORDER', 'testudines', 'Its name and its place on the tree'),
           ('019b6a00-002b-74bd-966f-b318e9dff322', 'eol-trochilidae-8021', 'FAMILY', 'trochilidae', 'Its name and its place on the tree'),
           ('019b6a00-0025-7ccd-a8f0-33aeec626af8', 'eol-corvidae-7557', 'FAMILY', 'corvidae', 'Its name and its place on the tree'),
           ('019b6a00-0025-75d7-abd3-58f09791423b', 'eol-turdidae-1603', 'FAMILY', 'turdidae', 'Its name and its place on the tree'),
           ('019b6a00-002d-7d76-b15c-4a482abbe76f', 'eol-fringillidae-7548', 'FAMILY', 'fringillidae', 'Its name and its place on the tree'),
           ('019b6a00-0029-7d9f-8171-cecd0ec582af', 'eol-columbidae-7978', 'FAMILY', 'columbidae', 'Its name and its place on the tree'),
           ('019b6a00-0023-7d63-ad09-6f3b18b5376c', 'eol-mimidae-7535', 'FAMILY', 'mimidae', 'Its name and its place on the tree'),
           ('019b6a00-0029-73ab-9fe4-0d10fca2d9d5', 'eol-tyrannidae-1601', 'FAMILY', 'tyrannidae', 'Its name and its place on the tree'),
           ('019b6a00-0023-7e98-bfa8-a71a0f3c6a67', 'eol-picidae-1595', 'FAMILY', 'picidae', 'Its name and its place on the tree'),
           ('019b6a00-0027-7c67-905b-1033c67b1282', 'eol-strigidae-8660', 'FAMILY', 'strigidae', 'Its name and its place on the tree'),
           ('019b6a00-002d-7dcd-aad3-bd715e0e54b0', 'eol-accipitridae-8016', 'FAMILY', 'accipitridae', 'Its name and its place on the tree'),
           ('019b6a00-002e-7f5f-96a6-4fb82ef4b15b', 'eol-cathartidae-2922049', 'FAMILY', 'cathartidae', 'Its name and its place on the tree'),
           ('019b6a00-002d-7975-a975-2d3560069dcc', 'eol-charadriidae-8011', 'FAMILY', 'charadriidae', 'Its name and its place on the tree'),
           ('019b6a00-002b-7f90-82b1-5771854d5f50', 'eol-phasianidae-7591', 'FAMILY', 'phasianidae', 'Its name and its place on the tree'),
           ('019b6a00-0025-70bd-9315-cb051582c8df', 'eol-anatidae-8027', 'FAMILY', 'anatidae', 'Its name and its place on the tree'),
           ('019b6a00-0033-7440-b340-a023e9f9db98', 'eol-phrynosomatidae-8105', 'FAMILY', 'phrynosomatidae', 'Its name and its place on the tree'),
           ('019b6a00-0025-7f1c-87a5-f137184a411b', 'eol-anguidae-1731', 'FAMILY', 'anguidae', 'Its name and its place on the tree'),
           ('019b6a00-0027-7021-8ef4-4906b905aba7', 'eol-scincidae-8109', 'FAMILY', 'scincidae', 'Its name and its place on the tree'),
           ('019b6a00-0029-7c70-9881-05bfed494a6b', 'eol-colubridae-1722', 'FAMILY', 'colubridae', 'Its name and its place on the tree'),
           ('019b6a00-0027-7898-a7e9-0ada1e448dd1', 'eol-viperidae-8116', 'FAMILY', 'viperidae', 'Its name and its place on the tree'),
           ('019b6a00-0025-7987-9217-27d62bce100d', 'eol-emydidae-8127', 'FAMILY', 'emydidae', 'Its name and its place on the tree'),
           ('019b6a00-0026-73d7-9dc3-251bd3a9c0d3', 'eol-calypte-45509650', 'GENUS', 'calypte', 'Its name and its place on the tree'),
           ('019b6a00-002c-7a91-89c9-561c60e06ef9', 'eol-aphelocoma-45509982', 'GENUS', 'aphelocoma', 'Its name and its place on the tree'),
           ('019b6a00-0024-733e-9cb0-a3292b6d7b24', 'eol-turdus-45510214', 'GENUS', 'turdus', 'Its name and its place on the tree'),
           ('019b6a00-002c-7704-b6c6-00dcbd48c791', 'eol-haemorhous-45510332', 'GENUS', 'haemorhous', 'Its name and its place on the tree'),
           ('019b6a00-0026-7674-b51f-daad04a9918f', 'eol-zenaida-45509401', 'GENUS', 'zenaida', 'Its name and its place on the tree'),
           ('019b6a00-0022-7ea6-a4dc-85d0422346ab', 'eol-mimus-45510148', 'GENUS', 'mimus', 'Its name and its place on the tree'),
           ('019b6a00-0028-747a-836e-b0da5c6fd2a6', 'eol-sayornis-45510885', 'GENUS', 'sayornis', 'Its name and its place on the tree'),
           ('019b6a00-0029-7179-821d-9f2055dcab7e', 'eol-dryobates-4425423', 'GENUS', 'dryobates', 'Its name and its place on the tree'),
           ('019b6a00-002c-78ec-9a9a-c58f404df960', 'eol-melanerpes-45509722', 'GENUS', 'melanerpes', 'Its name and its place on the tree'),
           ('019b6a00-002a-7418-9700-2894b4dcdc9f', 'eol-nucifraga-45509997', 'GENUS', 'nucifraga', 'Its name and its place on the tree'),
           ('019b6a00-0020-7ba1-b67f-78d22e1d7ae5', 'eol-bubo-45510726', 'GENUS', 'bubo', 'Its name and its place on the tree'),
           ('019b6a00-0022-712f-8ef4-5d0afbe9901f', 'eol-buteo-45511418', 'GENUS', 'buteo', 'Its name and its place on the tree'),
           ('019b6a00-002a-7e20-805e-515b2d978892', 'eol-cathartes-45511375', 'GENUS', 'cathartes', 'Its name and its place on the tree'),
           ('019b6a00-002c-7996-9093-5431e3cfd94a', 'eol-charadrius-45509154', 'GENUS', 'charadrius', 'Its name and its place on the tree'),
           ('019b6a00-002a-765b-ad05-2148fe799159', 'eol-meleagris-45510618', 'GENUS', 'meleagris', 'Its name and its place on the tree'),
           ('019b6a00-0020-744e-846c-73e497c57f20', 'eol-anas-45510553', 'GENUS', 'anas', 'Its name and its place on the tree'),
           ('019b6a00-0029-7f05-af1f-087615486cb9', 'eol-sceloporus-19576', 'GENUS', 'sceloporus', 'Its name and its place on the tree'),
           ('019b6a00-0023-76a9-b9eb-b4663adc259b', 'eol-elgaria-35993', 'GENUS', 'elgaria', 'Its name and its place on the tree'),
           ('019b6a00-0029-7739-ac50-d143e90eb12d', 'eol-plestiodon-35582', 'GENUS', 'plestiodon', 'Its name and its place on the tree'),
           ('019b6a00-0027-7b62-812b-5fa94234ee5e', 'eol-pituophis-35537', 'GENUS', 'pituophis', 'Its name and its place on the tree'),
           ('019b6a00-0025-7809-989f-b8c4a7d63f23', 'eol-crotalus-15711', 'GENUS', 'crotalus', 'Its name and its place on the tree'),
           ('019b6a00-0021-755f-97a4-61d82a20bc15', 'eol-contia-35661', 'GENUS', 'contia', 'Its name and its place on the tree'),
           ('019b6a00-002d-7b1e-9378-721cefbd53f9', 'eol-lampropeltis-17021', 'GENUS', 'lampropeltis', 'Its name and its place on the tree'),
           ('019b6a00-0029-79e3-b517-1bc97a2cbd5f', 'eol-thamnophis-32426', 'GENUS', 'thamnophis', 'Its name and its place on the tree'),
           ('019b6a00-0027-7dcf-a501-47c37b9c42cf', 'eol-trachemys-14535', 'GENUS', 'trachemys', 'Its name and its place on the tree'),
           ('019b6a00-0029-7a8c-a83e-9307f827e8b2', 'eol-actinemys-2815685', 'GENUS', 'actinemys', 'Its name and its place on the tree'),
           ('019b6a00-0032-7d23-b155-6f7cb6ef9055', 'eol-calypte-anna-45509651', 'SPECIES', 'calypte-anna', 'Its name and its place on the tree'),
           ('019b6a00-003a-7037-bc60-3ab2e93f3708', 'animal-diversity-web-calypte-anna', 'SPECIES', 'calypte-anna', 'Diet, when it is active, chicks'),
           ('019b6a00-0032-7bfc-b504-4bfb948c0287', 'audubon-annas-hummingbird', 'SPECIES', 'calypte-anna', 'Diet, nest'),
           ('019b6a00-0046-7ee7-841a-19787504f8ce', 'eol-aphelocoma-californica-45509986', 'SPECIES', 'aphelocoma-californica', 'Its name and its place on the tree'),
           ('019b6a00-004e-78bd-a635-d93652855dde', 'animal-diversity-web-aphelocoma-californica', 'SPECIES', 'aphelocoma-californica', 'Diet, when it is active, chicks'),
           ('019b6a00-003f-7b37-8457-8d57cb1a4034', 'audubon-california-scrub-jay', 'SPECIES', 'aphelocoma-californica', 'Diet, nest'),
           ('019b6a00-003e-7746-879d-74f7e3aecb43', 'eol-turdus-migratorius-45510233', 'SPECIES', 'turdus-migratorius', 'Its name and its place on the tree'),
           ('019b6a00-0046-70b5-a0a9-f4a9e48101c6', 'animal-diversity-web-turdus-migratorius', 'SPECIES', 'turdus-migratorius', 'Diet, when it is active, nest, chicks'),
           ('019b6a00-0035-73ad-b4da-0932734af64e', 'audubon-american-robin', 'SPECIES', 'turdus-migratorius', 'Diet, nest'),
           ('019b6a00-0042-7578-91d8-2013f60ed273', 'eol-haemorhous-mexicanus-45510335', 'SPECIES', 'haemorhous-mexicanus', 'Its name and its place on the tree'),
           ('019b6a00-004a-7dc9-91d9-37002a96b26a', 'animal-diversity-web-carpodacus-mexicanus', 'SPECIES', 'haemorhous-mexicanus', 'Diet, when it is active, nest, chicks'),
           ('019b6a00-0034-78bf-83c6-ee63ddb8f12b', 'audubon-house-finch', 'SPECIES', 'haemorhous-mexicanus', 'Diet, nest'),
           ('019b6a00-003e-73a9-a9d8-0b0a1a531435', 'birds-of-stanford-house-finch', 'SPECIES', 'haemorhous-mexicanus', 'Diet, chicks'),
           ('019b6a00-003a-7131-aad0-f427f16e6f44', 'eol-zenaida-macroura-45509402', 'SPECIES', 'zenaida-macroura', 'Its name and its place on the tree'),
           ('019b6a00-0042-7aa8-bec4-a13ea7c1b0bb', 'animal-diversity-web-zenaida-macroura', 'SPECIES', 'zenaida-macroura', 'Diet, when it is active, chicks'),
           ('019b6a00-0032-7a58-86dc-960466bcdc44', 'audubon-mourning-dove', 'SPECIES', 'zenaida-macroura', 'Diet, nest'),
           ('019b6a00-003c-7670-b6f1-109dde7e3d5e', 'eol-mimus-polyglottos-45510149', 'SPECIES', 'mimus-polyglottos', 'Its name and its place on the tree'),
           ('019b6a00-0044-7fc6-87c9-a90a5fb5112b', 'animal-diversity-web-mimus-polyglottos', 'SPECIES', 'mimus-polyglottos', 'Diet, when it is active, nest, chicks'),
           ('019b6a00-003a-752c-b919-6b77e4028781', 'audubon-northern-mockingbird', 'SPECIES', 'mimus-polyglottos', 'Diet, nest'),
           ('019b6a00-003e-7a35-93c7-a6d21c9a4109', 'eol-sayornis-nigricans-45510887', 'SPECIES', 'sayornis-nigricans', 'Its name and its place on the tree'),
           ('019b6a00-0033-767a-9bf5-68ef24eb2d33', 'audubon-black-phoebe', 'SPECIES', 'sayornis-nigricans', 'Diet, nest'),
           ('019b6a00-003d-78a1-bbc9-d1e2e9c1543d', 'birds-of-stanford-black-phoebe', 'SPECIES', 'sayornis-nigricans', 'Diet, nest, chicks'),
           ('019b6a00-0045-7d2b-bf81-f672face1aa8', 'american-bird-conservancy-black-phoebe', 'SPECIES', 'sayornis-nigricans', 'Diet, when it is active'),
           ('019b6a00-003e-7ab3-8c24-f2aa0626898c', 'eol-dryobates-nuttallii-912560', 'SPECIES', 'dryobates-nuttallii', 'Its name and its place on the tree'),
           ('019b6a00-003b-75e9-8ecb-e2c639e02620', 'audubon-nuttalls-woodpecker', 'SPECIES', 'dryobates-nuttallii', 'Diet, nest'),
           ('019b6a00-0045-70c0-a1f1-7f8a2d3c2f9c', 'birds-of-stanford-nuttalls-woodpecker', 'SPECIES', 'dryobates-nuttallii', 'Diet, nest, chicks'),
           ('019b6a00-0048-77fc-9bd4-67e2a370276f', 'eol-melanerpes-formicivorus-45509727', 'SPECIES', 'melanerpes-formicivorus', 'Its name and its place on the tree'),
           ('019b6a00-0061-737e-aae3-aa32beb46c1a', 'animal-diversity-web-melanerpes-formicivorus-acorn-woodpecker', 'SPECIES', 'melanerpes-formicivorus', 'Diet, nest'),
           ('019b6a00-003c-795e-ab99-a742a68b7051', 'audubon-acorn-woodpecker', 'SPECIES', 'melanerpes-formicivorus', 'Diet, nest'),
           ('019b6a00-0042-7583-b725-f1f4cedd8c11', 'eol-nucifraga-columbiana-45509998', 'SPECIES', 'nucifraga-columbiana', 'Its name and its place on the tree'),
           ('019b6a00-005c-71b4-8c7e-9c04a73afc47', 'animal-diversity-web-nucifraga-columbiana-clarks-nutcracker', 'SPECIES', 'nucifraga-columbiana', 'Diet, nest, chicks'),
           ('019b6a00-003a-75aa-9bad-59051db24a04', 'audubon-clarks-nutcracker', 'SPECIES', 'nucifraga-columbiana', 'Diet, nest'),
           ('019b6a00-003a-7ee7-95ad-5e29123aa5f0', 'eol-bubo-virginianus-45510728', 'SPECIES', 'bubo-virginianus', 'Its name and its place on the tree'),
           ('019b6a00-0053-77d0-a45a-4c0408a13e61', 'animal-diversity-web-bubo-virginianus-great-horned-owl', 'SPECIES', 'bubo-virginianus', 'Diet, when it is active, nest, chicks'),
           ('019b6a00-0035-743c-ad0a-15b954a05d4b', 'audubon-great-horned-owl', 'SPECIES', 'bubo-virginianus', 'Diet, when it is active, nest'),
           ('019b6a00-003c-7b20-a42e-bb9bd4945032', 'eol-buteo-jamaicensis-45511426', 'SPECIES', 'buteo-jamaicensis', 'Its name and its place on the tree'),
           ('019b6a00-0054-7b23-83a6-80ec61e412ae', 'animal-diversity-web-buteo-jamaicensis-red-tailed-hawk', 'SPECIES', 'buteo-jamaicensis', 'Diet, when it is active, chicks'),
           ('019b6a00-0035-7066-8ef3-51d9cc31effc', 'audubon-red-tailed-hawk', 'SPECIES', 'buteo-jamaicensis', 'Diet'),
           ('019b6a00-0036-73e8-becf-2cb1ca154e7c', 'eol-cathartes-aura-45511376', 'SPECIES', 'cathartes-aura', 'Its name and its place on the tree'),
           ('019b6a00-004d-742b-81b2-6f10c1d53748', 'animal-diversity-web-cathartes-aura-turkey-vulture', 'SPECIES', 'cathartes-aura', 'Diet, when it is active, nest, chicks'),
           ('019b6a00-0031-7193-8d0d-f6519e6811a7', 'audubon-turkey-vulture', 'SPECIES', 'cathartes-aura', 'Diet, nest'),
           ('019b6a00-0042-76bf-a838-061eb17ce404', 'eol-charadrius-vociferus-45509159', 'SPECIES', 'charadrius-vociferus', 'Its name and its place on the tree'),
           ('019b6a00-0053-7df0-a1ba-87d346f3a83d', 'animal-diversity-web-charadrius-vociferus-killdeer', 'SPECIES', 'charadrius-vociferus', 'Diet, when it is active, nest, chicks'),
           ('019b6a00-0031-73e8-a7ea-7b74e4e53a91', 'audubon-killdeer', 'SPECIES', 'charadrius-vociferus', 'Diet, nest, chicks'),
           ('019b6a00-0040-74e7-a466-770a1beeaae3', 'eol-meleagris-gallopavo-45510619', 'SPECIES', 'meleagris-gallopavo', 'Its name and its place on the tree'),
           ('019b6a00-0054-777d-a084-50b5cc8eda7e', 'animal-diversity-web-meleagris-gallopavo-wild-turkey', 'SPECIES', 'meleagris-gallopavo', 'Diet, when it is active, nest, chicks'),
           ('019b6a00-0033-793e-9c7c-b45f0c6ce0f6', 'audubon-wild-turkey', 'SPECIES', 'meleagris-gallopavo', 'Diet, nest, chicks'),
           ('019b6a00-003e-7b18-b8e7-9a0a66785a64', 'eol-anas-platyrhynchos-45510559', 'SPECIES', 'anas-platyrhynchos', 'Its name and its place on the tree'),
           ('019b6a00-004e-7da1-b457-e2d185cb8a36', 'animal-diversity-web-anas-platyrhynchos-mallard', 'SPECIES', 'anas-platyrhynchos', 'Diet, nest'),
           ('019b6a00-002e-7769-8b63-ccc2965c53fd', 'audubon-mallard', 'SPECIES', 'anas-platyrhynchos', 'Diet, nest, chicks'),
           ('019b6a00-0041-7c75-9dea-abe801b23bdf', 'biokids-anas-platyrhynchos-mallard', 'SPECIES', 'anas-platyrhynchos', 'Diet, when it is active, nest, chicks'),
           ('019b6a00-003f-7cba-8a65-af4c2cdf4177', 'pa-game-commission-mallard-ducks', 'SPECIES', 'anas-platyrhynchos', 'Diet, nest, chicks'),
           ('019b6a00-0046-7ac1-b117-01a548e3d797', 'eol-sceloporus-occidentalis-790717', 'SPECIES', 'sceloporus-occidentalis', 'Its name and its place on the tree'),
           ('019b6a00-006d-7e6d-8026-ad1b3f1f9db3', 'californiaherps-great-basin-fence-lizard-sceloporus-occidentalis-longipes', 'SPECIES', 'sceloporus-occidentalis', 'Diet, when it is active, eggs or live young'),
           ('019b6a00-0032-70a5-b023-d89316692642', 'uc-ipm-lizards', 'SPECIES', 'sceloporus-occidentalis', 'Venom, eggs or live young'),
           ('019b6a00-0042-71e2-982b-e7456f2716b5', 'eol-elgaria-multicarinata-794874', 'SPECIES', 'elgaria-multicarinata', 'Its name and its place on the tree'),
           ('019b6a00-0061-7162-886c-86372ac1aabe', 'californiaherps-southern-alligator-lizard-elgaria-multicarinata', 'SPECIES', 'elgaria-multicarinata', 'Diet, when it is active, eggs or live young'),
           ('019b6a00-006d-745a-bca6-fdf8015ae8a6', 'city-of-san-diego-southern-california-wildlife-native-reptiles-rattlesnakes', 'SPECIES', 'elgaria-multicarinata', 'Venom'),
           ('019b6a00-0030-768a-b0f5-0c75495f6e34', 'uc-ipm-lizards', 'SPECIES', 'elgaria-multicarinata', 'Venom'),
           ('019b6a00-0076-744e-bec5-46798fe551b5', 'pmc-functional-and-structural-diversification-of-the-anguimorpha-lizard-venom-system', 'SPECIES', 'elgaria-multicarinata', 'Venom: toxin-type proteins in its relatives, not reported for this species'),
           ('019b6a00-0048-7cb8-9f5d-cfdb1c55565f', 'eol-plestiodon-skiltonianus-47048070', 'SPECIES', 'plestiodon-skiltonianus', 'Its name and its place on the tree'),
           ('019b6a00-006b-747a-ab16-e6250c82ce5c', 'californiaherps-northwestern-skink-plestiodon-skiltonianus-skiltonianus', 'SPECIES', 'plestiodon-skiltonianus', 'Diet, when it is active, eggs or live young'),
           ('019b6a00-0032-75aa-87f4-e37c12b384cb', 'uc-ipm-lizards', 'SPECIES', 'plestiodon-skiltonianus', 'Venom'),
           ('019b6a00-0056-7ba0-8211-4a71f9b33e26', 'missouri-conservation-a-guide-to-missouris-lizards', 'SPECIES', 'plestiodon-skiltonianus', 'Venom'),
           ('019b6a00-0040-743c-a392-6be925691f1f', 'eol-pituophis-catenifer-47046707', 'SPECIES', 'pituophis-catenifer', 'Its name and its place on the tree'),
           ('019b6a00-0055-71b8-9451-67ccbb0832f5', 'animal-diversity-web-pituophis-catenifer-gopher-snake', 'SPECIES', 'pituophis-catenifer', 'Diet, when it is active, venom, eggs or live young'),
           ('019b6a00-0030-75a0-bc8c-a4308809cc55', 'cdfw-rattlesnake', 'SPECIES', 'pituophis-catenifer', 'Venom'),
           ('019b6a00-0061-7231-9727-dae637ce43f3', 'californiaherps-pacific-gophersnake-pituophis-catenifer-catenifer', 'SPECIES', 'pituophis-catenifer', 'Diet, when it is active, venom, eggs or live young'),
           ('019b6a00-003a-73ed-bc0e-a20bc4726d52', 'eol-crotalus-oreganus-289213', 'SPECIES', 'crotalus-oreganus', 'Its name and its place on the tree'),
           ('019b6a00-0065-7b37-9906-ef5b574df5fb', 'californiaherps-northern-pacific-rattlesnake-crotalus-oreganus-oreganus', 'SPECIES', 'crotalus-oreganus', 'Diet, when it is active, venom, eggs or live young, safety advice'),
           ('019b6a00-002e-7183-a290-3b7351d0cd39', 'cdfw-rattlesnake', 'SPECIES', 'crotalus-oreganus', 'Venom, safety advice'),
           ('019b6a00-0044-717f-8e2d-64feb173359e', 'california-poison-control-rattlesnakes', 'SPECIES', 'crotalus-oreganus', 'Venom, safety advice'),
           ('019b6a00-0039-766e-b5b0-f0d288818c78', 'cdc-venomous-snakes-at-work', 'SPECIES', 'crotalus-oreganus', 'Safety advice'),
           ('019b6a00-0032-73d1-b59c-97c3861f7c46', 'eol-contia-tenuis-454890', 'SPECIES', 'contia-tenuis', 'Its name and its place on the tree'),
           ('019b6a00-004c-7308-bb87-c5f2784c3a18', 'animal-diversity-web-contia-tenuis-sharptail-snake', 'SPECIES', 'contia-tenuis', 'Diet, when it is active, eggs or live young'),
           ('019b6a00-0051-79a1-9206-1edf73499239', 'californiaherps-common-sharp-tailed-snake-contia-tenuis', 'SPECIES', 'contia-tenuis', 'Diet, eggs or live young'),
           ('019b6a00-0039-7fa9-b0be-b7bcbac8283f', 'burke-museum-sharp-tailed-snake', 'SPECIES', 'contia-tenuis', 'Diet, eggs or live young'),
           ('019b6a00-0049-729e-90f9-eabfa219e1ae', 'eol-lampropeltis-californiae-1280648', 'SPECIES', 'lampropeltis-californiae', 'Its name and its place on the tree'),
           ('019b6a00-0062-7eb7-99bb-d3f9c56dd191', 'californiaherps-california-kingsnake-lampropeltis-californiae', 'SPECIES', 'lampropeltis-californiae', 'Diet, when it is active, venom, eggs or live young'),
           ('019b6a00-0055-7b8a-b640-88e2596ddac8', 'colorado-parks-and-wildlife-california-kingsnake', 'SPECIES', 'lampropeltis-californiae', 'Diet, venom, eggs or live young'),
           ('019b6a00-0040-7dc9-b7f6-96fa12ce81a5', 'la-zoo-california-kingsnake', 'SPECIES', 'lampropeltis-californiae', 'Diet, when it is active, venom'),
           ('019b6a00-003a-754c-aa7b-a6326933a790', 'msd-manual-snakebites', 'SPECIES', 'lampropeltis-californiae', 'Venom'),
           ('019b6a00-003f-7bbb-b94b-a2b22cd8ad50', 'eol-thamnophis-sirtalis-1055202', 'SPECIES', 'thamnophis-sirtalis', 'Its name and its place on the tree'),
           ('019b6a00-006f-76a5-a26d-a7944c02e87a', 'californiaherps-california-red-sided-gartersnake-thamnophis-sirtalis-infernalis', 'SPECIES', 'thamnophis-sirtalis', 'Diet, when it is active, venom, eggs or live young'),
           ('019b6a00-0052-749c-ae03-b6cc6d3c31df', 'tennessee-poison-center-are-garter-snakes-venomous', 'SPECIES', 'thamnophis-sirtalis', 'Venom'),
           ('019b6a00-005c-7eae-b454-8ed0850ab218', 'animal-diversity-web-thamnophis-sirtalis-common-garter-snake', 'SPECIES', 'thamnophis-sirtalis', 'Diet, when it is active, venom, eggs or live young'),
           ('019b6a00-0056-7118-891d-3fcd746d9fa7', 'bc-environment-sharp-tailed-snake-identification-guide', 'SPECIES', 'thamnophis-sirtalis', 'Venom: calls garter snakes harmless; more cautious sources were followed'),
           ('019b6a00-003c-71c2-b66c-5e8312b30609', 'eol-trachemys-scripta-52570494', 'SPECIES', 'trachemys-scripta', 'Its name and its place on the tree'),
           ('019b6a00-0050-7e7e-9284-c16bde794c37', 'animal-diversity-web-trachemys-scripta-pond-slider', 'SPECIES', 'trachemys-scripta', 'Diet, when it is active, eggs or live young'),
           ('019b6a00-0058-7403-8823-89345c0058f7', 'californiaherps-red-eared-slider-trachemys-scripta-elegans', 'SPECIES', 'trachemys-scripta', 'Diet, when it is active, eggs or live young'),
           ('019b6a00-0059-79b5-8c09-61949e75d266', 'turtle-conservation-society-are-there-any-poisonous-turtles', 'SPECIES', 'trachemys-scripta', 'Venom'),
           ('019b6a00-0040-7d53-accd-d73ff8c22f7a', 'eol-actinemys-marmorata-52231874', 'SPECIES', 'actinemys-marmorata', 'Its name and its place on the tree'),
           ('019b6a00-005c-737e-aa6c-e95988b55b5e', 'californiaherps-northwestern-pond-turtle-actinemys-marmorata', 'SPECIES', 'actinemys-marmorata', 'Diet, when it is active, eggs or live young'),
           ('019b6a00-004e-7c21-acf1-4b3f04aef618', 'national-park-service-northwestern-pond-turtle', 'SPECIES', 'actinemys-marmorata', 'Diet, eggs or live young'),
           ('019b6a00-005b-7418-91ec-0382cc41f53c', 'turtle-conservation-society-are-there-any-poisonous-turtles', 'SPECIES', 'actinemys-marmorata', 'Venom'),
           ('019b6a00-002d-731a-8c62-f86250f30edc', 'biokids-viperidae-vipers', 'FAMILY', 'viperidae', 'Venom'),
           ('019b6a00-002b-7437-b53f-cc14e9e81697', 'pmc-managing-snakebite', 'FAMILY', 'viperidae', 'Venom'),
           ('019b6a00-0025-7647-967c-9839be448906', 'cdfw-rattlesnake', 'FAMILY', 'viperidae', 'Safety advice'),
           ('019b6a00-003b-7593-bf6e-a815e8b29bcc', 'california-poison-control-rattlesnakes', 'FAMILY', 'viperidae', 'Safety advice'),
           ('019b6a00-0030-76be-a64a-bc2d4e32dc2c', 'cdc-venomous-snakes-at-work', 'FAMILY', 'viperidae', 'Safety advice'),
           ('019b6a00-0056-7fa9-abb0-629fb12c7360', 'doi-energetics-lifestyle-and-reproduction-in-birds', 'SPECIES', 'melanerpes-formicivorus', 'Chicks, through TraitBank'),
           ('019b6a00-0050-785f-be58-158fd6662e7f', 'doi-energetics-lifestyle-and-reproduction-in-birds', 'SPECIES', 'buteo-jamaicensis', 'Nest, through TraitBank')
         ) AS v (id, citation, subject_rank, subject_name, note)
    JOIN citation c ON c.name = v.citation;

    CREATE OR REPLACE VIEW catalog_search_token AS
              SELECT token, slug, is_slug, domain, entity_type FROM insect_catalog_token
    UNION ALL SELECT token, slug, is_slug, domain, entity_type FROM arachnid_catalog_token
    UNION ALL SELECT token, slug, is_slug, domain, entity_type FROM vertebrate_catalog_token
    UNION ALL SELECT token, slug, is_slug, domain, entity_type FROM plant_catalog_token
    UNION ALL SELECT token, slug, is_slug, domain, entity_type FROM chemistry_catalog_token;

    SELECT count(*) INTO loaded FROM vertebrate_species;
    RAISE NOTICE 'added % vertebrate species', loaded;
END
$vertebrates$;
