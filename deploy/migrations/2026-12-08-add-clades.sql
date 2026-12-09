-- One-off: add the clades domain to a database db-init built before it (2026-12-08, clades finish step 5).
-- Runbook: docs/runbooks/local-stack.md, "Adding the clades (one-off)".
--
-- It creates the tables clade, clade_lower_boundary and clade_reference with their indexes, exactly as
-- domains/clades/clades-repository-rdbms/src/main/resources/schema/clades.sql defines them (without its DROPs), so
-- db-init's drift check passes afterwards, and inserts the 32 curated clades, the lower boundaries of the 10
-- between-rungs clades and their 10 references, as domains/clades/clades-repository-test/src/main/resources/clades/
-- clades.json and clade-references.json hold them (each reference keeps its UUIDv7 id).
--
-- It refuses (RAISE EXCEPTION, nothing changed) when any of the three tables already exists. It is one DO block, so it
-- is one statement and one transaction: it either adds everything or changes nothing, with or without psql's
-- --single-transaction. It touches no other table. It is not applied automatically; run it by hand against the hosted
-- database before deploying the build that composes clades. The clades read EOL's tree, so their trails appear once
-- the EOL importer has filled eol_hierarchy (2026-12-09-add-eol-hierarchy.sql). Tested by AddCladesMigrationIT.

DO $clades$
DECLARE
    existing TEXT[] := ARRAY[]::TEXT[];
BEGIN
    IF to_regclass('clade') IS NOT NULL THEN existing := existing || 'clade'::TEXT; END IF;
    IF to_regclass('clade_lower_boundary') IS NOT NULL THEN existing := existing || 'clade_lower_boundary'::TEXT; END IF;
    IF to_regclass('clade_reference') IS NOT NULL THEN existing := existing || 'clade_reference'::TEXT; END IF;
    IF cardinality(existing) > 0 THEN
        RAISE EXCEPTION 'Refusing to add the clades: % already exist(s). Nothing was changed.',
            array_to_string(existing, ', ');
    END IF;

    CREATE TABLE clade (
        id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
        name                   VARCHAR(64)  NOT NULL UNIQUE,
        display_name           VARCHAR(128) NOT NULL,
        placement_kind         VARCHAR(16)  NOT NULL CHECK (placement_kind IN ('ON_EOL', 'BETWEEN_RUNGS')),
        eol_node               VARCHAR(32)  NOT NULL,            -- EOL page id, no FK
        description_preschool  TEXT NOT NULL,
        description_elementary TEXT NOT NULL,
        description_secondary  TEXT NOT NULL,
        description_university TEXT NOT NULL
    );
    CREATE INDEX clade_eol_node_idx ON clade (eol_node);
    -- One bookmark per EOL node (the command's uniqueBookmark rule), held here too so two concurrent saves cannot both
    -- pass the command's check. A between-rungs clade's eol_node is its upper boundary, which many clades may share.
    CREATE UNIQUE INDEX clade_bookmark_eol_node_uq ON clade (eol_node) WHERE placement_kind = 'ON_EOL';

    CREATE TABLE clade_lower_boundary (
        clade_id BIGINT      NOT NULL REFERENCES clade(id),
        eol_node VARCHAR(32) NOT NULL,                           -- EOL page id, no FK
        PRIMARY KEY (clade_id, eol_node)
    );
    CREATE INDEX clade_lower_boundary_eol_node_idx ON clade_lower_boundary (eol_node);

    -- The CladeReference entity: its own UUIDv7 key, one row per citation recognising a clade.
    CREATE TABLE clade_reference (
        id            UUID         PRIMARY KEY,
        clade_id      BIGINT       NOT NULL REFERENCES clade(id),
        citation_name VARCHAR(200) NOT NULL,                     -- library citation slug, no FK
        UNIQUE (clade_id, citation_name)
    );

    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('eukaryota', 'Eukaryota', 'ON_EOL', '2908256',
            'Every plant, animal, mushroom, and tiny pond creature you can see is made of cells with a little control room inside called a nucleus. All of those living things belong to one big family called Eukaryota.',
            'Eukaryota is the part of the tree of life that contains all living things whose cells have a nucleus — the small sac inside the cell that holds the DNA. Plants, animals, fungi, and most of the wiggly creatures you can see in pond water are eukaryotes. Bacteria are not eukaryotes — their cells are simpler and have no nucleus.',
            'Eukaryota is one of the three domains of life (alongside Bacteria and Archaea), defined by membrane-bound organelles and a true nucleus. Multicellular life — animals, land plants, fungi — is exclusively eukaryotic, as are most familiar microorganisms (amoebae, ciliates, diatoms). Eukaryotic cells originated through endosymbiosis: a host archaeon engulfed an alphaproteobacterium that became the mitochondrion, and in the plant lineage a cyanobacterium became the chloroplast.',
            'Domain Eukaryota — sister to the Asgard archaea in current rooted tree reconstructions; crown-group age estimated at 1.8–2.1 Ga with the Last Eukaryotic Common Ancestor (LECA) inferred to have been mitochondriate, sexually reproducing, and equipped with a full complement of cytoskeletal and membrane-trafficking machinery. The clade is the root of every other clade in this kernel; its parent reference is intentionally null. Holds no declared traits at this node — life-history attributes attach further down the tree (Metaboly on Holometabola, photosynthesis on Archaeplastida, etc.).');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('animalia', 'Animalia', 'ON_EOL', '1',
            'Animals are living things that have to eat other living things to grow. They cannot make their own food like plants do. Dogs, beetles, fish, and you are all animals.',
            'Animalia is the part of the tree of life that includes every animal — mammals, birds, reptiles, fish, insects, spiders, worms, sponges, and many more. Animals are multicellular and have to eat other organisms because they cannot make food from sunlight. Most animals can move on their own, at least at some point in their life.',
            'Kingdom Animalia is the clade of multicellular, heterotrophic eukaryotes that develop from a blastula and (with rare exceptions) ingest food rather than absorb it. Animal cells lack cell walls, which allows for the diversity of tissue types and rapid movement. Major animal phyla include Porifera (sponges), Cnidaria (jellyfish and corals), Mollusca, Annelida (segmented worms), Arthropoda, Echinodermata, and Chordata (vertebrates and their close relatives).',
            'Kingdom Animalia (Metazoa) — monophyletic clade sister to Choanoflagellata within Opisthokonta. Crown-group age approximately 650 Ma. Defined by collagen-based extracellular matrix, gap junctions, and the developmental signalling pathways (Wnt, Notch, Hedgehog) that pattern multicellular body plans. All animals are heterotrophs; the few endosymbiotic exceptions (corals with zooxanthellae, Elysia slugs with kleptoplasts) retain animal phylogeny while exploiting algal photosynthesis. No clade-level traits are declared on Animalia in the current kernel — animal-wide attributes (e.g., the Hox cluster, neural crest in vertebrates) are introduced at the sub-clades that originated them.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('arthropoda', 'Arthropoda', 'ON_EOL', '164',
            'Arthropods are animals with a hard outside, jointed legs, and a body made of repeating parts. Beetles, butterflies, crabs, and spiders are all arthropods.',
            'Arthropoda is the part of the animal tree that includes insects, spiders, scorpions, crabs, lobsters, centipedes, and millipedes. Every arthropod has a hard outer covering called an exoskeleton, a body built of repeating sections called segments, and legs with bendable joints. Because the exoskeleton cannot stretch, arthropods must shed it and grow a new one as they get bigger — this is called moulting.',
            'Phylum Arthropoda is the most species-rich phylum in Animalia, defined by a chitinous exoskeleton, a segmented body, paired jointed appendages, and growth by ecdysis (moulting). Major sub-groups include Chelicerata (spiders, scorpions, horseshoe crabs), Myriapoda (centipedes and millipedes), Crustacea (crabs, lobsters, isopods), and Hexapoda (insects and springtails). Arthropods occupy nearly every habitat — terrestrial, freshwater, marine, and parasitic — and are central to most ecological food webs.',
            'Phylum Arthropoda — earliest crown-group fossils from the Cambrian (Sirius Passet, Chengjiang faunas, ~520 Ma); Ediacaran stem forms suggested but disputed. Synapomorphies include chitinous, sclerotised exoskeleton; tagmosis (regional body specialisation); jointed appendages with intrinsic musculature; and ecdysis under control of ecdysone. The clade is the largest in Animalia by described species count (~1.2 million, mostly insects) and an order of magnitude larger by extant species estimates. Pancrustacea (Crustacea + Hexapoda) is the prevailing molecular topology, making insects derived crustaceans phylogenetically. No traits attached at this node in the current kernel; future trait declarations might include cuticle ultrastructure or moulting hormone signalling once a consumer needs them.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('insecta', 'Insecta', 'ON_EOL', '344',
            'Insects are little animals with six legs and a body in three pieces — a head, a middle, and a back end. Many of them have wings, like flies and butterflies and bees.',
            'Insecta is the part of the arthropod tree that has six legs and a body split into three parts: head, thorax, and abdomen. Most insects have a pair of antennae on their head and one or two pairs of wings as adults. Bees, beetles, ants, flies, dragonflies, grasshoppers, and butterflies are all insects. Spiders are not insects — they have eight legs and a different body plan.',
            'Class Insecta is the most species-rich clade of animals, with over a million described species. Diagnostic features include a three-tagma body (head, thorax, abdomen), three pairs of thoracic legs, one pair of antennae, and (in most orders) two pairs of wings on the meso- and metathorax. Insects are the only invertebrates that have evolved powered flight, and that innovation is associated with the diversification of every major terrestrial habitat. Sub-clades range from primitive wingless silverfish (Zygentoma) and hemimetabolous dragonflies (Odonata) and bugs (Hemiptera) through to the highly diverse Holometabola.',
            'Class Insecta within Hexapoda — sister to Entognatha (springtails, proturans, diplurans). Crown-group fossils from the Early Devonian Rhynie chert (Rhyniognatha hirsti, ~410 Ma); winged insects (Pterygota) by the Carboniferous. Cladogram order: Archaeognatha → Zygentoma → Palaeoptera (Odonata + Ephemeroptera) → Neoptera, with Neoptera subdivided into Polyneoptera (orthopteroids and plecopteroids), Paraneoptera (hemipteroids), and Holometabola. Tracheal respiration via spiracles, malpighian tubule excretion, and a hexapodous gait are class-level synapomorphies; metaboly is not — that originates one node further down in Holometabola, which is precisely why this kernel routes life-stage modelling through clade traversal rather than smearing it across Insecta.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('holometabola', 'Holometabola', 'ON_EOL', '3016961',
            'Some insects start out looking very different from their grown-up shape. A caterpillar turns into a butterfly; a grub turns into a beetle. Insects that do this big change are called holometabolous.',
            'Holometabola is the part of the insect tree whose members go through complete metamorphosis: egg → larva → pupa → adult. The larva is the eating and growing stage (like a caterpillar), the pupa is a resting stage where the body is rebuilt, and the adult is the flying, mating stage. Butterflies, moths, beetles, flies, bees, wasps, and ants are all holometabolous. Grasshoppers and true bugs are not — their young already look mostly like the adult.',
            'Superorder Holometabola (sometimes called Endopterygota) is the clade of insects that undergo complete metamorphosis: a morphologically distinct larva that is highly specialised for feeding, a non-feeding pupa during which adult tissues develop, and a winged adult specialised for dispersal and reproduction. The four-stage life cycle decouples larval and adult ecological niches and is the strongest single predictor of insect diversification — over 60% of all described insect species belong to Holometabola.',
            'Holometabola — strongly supported monophyletic clade containing Neuropterida (lacewings and relatives), Coleoptera, Strepsiptera, Hymenoptera, Mecoptera, Siphonaptera, Diptera, Trichoptera, and Lepidoptera. Crown-group origin in the Late Carboniferous to Early Permian; the four-stage life history is hypothesised to derive from a heterochronic shift in pronymphal expression in a hemimetabolous ancestor. This is the originating node for complete metamorphosis — the natural home for a Metaboly trait declaration once the Phase 2 trait type lands. The kernel declares no traits itself; the insects domain will declare Holometabola → MetabolyTrait(Holometabolous), and every descendant (Lepidoptera, Coleoptera, Hymenoptera, …) resolves the trait via clade traversal rather than duplicating it on each rank-level record.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('hemiptera', 'Hemiptera', 'ON_EOL', '539',
            'Some bugs drink the juice from plants or other animals through a tiny straw on their face. Leafhoppers, aphids, and stink bugs are all true bugs. Their babies look like little wingless copies of their parents.',
            'True bugs all share one tool: a piercing-sucking mouth that works like a hypodermic needle, used to drink fluids — plant sap, animal blood, or sometimes another bug. Leafhoppers, cicadas, aphids, stink bugs, water striders, and bed bugs are all hemipterans. Unlike butterflies or beetles, they do not go through a caterpillar or grub stage; a newly hatched nymph already looks like a small wingless adult and gains wings only at the final moult.',
            'Hemiptera is the largest hemimetabolous order — over 80,000 described species. Diagnostic feature: a piercing-sucking rostrum (stylet bundle housed in a labial sheath) used to feed on phloem, xylem, plant tissue, or animal hemolymph. The order subdivides into Heteroptera (true bugs sensu stricto — stink bugs, assassin bugs, water striders), Auchenorrhyncha (cicadas, leafhoppers, planthoppers — phloem and xylem feeders), and Sternorrhyncha (aphids, whiteflies, scale insects, psyllids — soft-bodied phloem feeders). All hemipterans share hemimetabolous development; nymphs and adults occupy the same trophic niche, distinguishing them from holometabolan groups whose larval and adult roles diverge sharply.',
            'Order Hemiptera within Paraneoptera — sister to Thysanoptera (thrips) and the psocodean ancestors of lice. Crown group from the Early Permian; the three suborders (Heteroptera, Auchenorrhyncha, Sternorrhyncha) are well-supported as monophyletic, with traditional ''Homoptera'' now recognised as paraphyletic. Mouthpart apomorphy: mandibles and maxillae modified into stylets that interlock to form a food canal (drawing fluid up) and a salivary canal (delivering enzymes downward); the labium forms a non-piercing sheath. Salivary chemistry varies by feeding guild — phytophagous hemipterans inject pectinases, cellulases, and proteinases that degrade plant cell walls and trigger systemic responses (hopperburn, gall formation, plant-virus transmission); haematophagous taxa inject anticoagulants. Lifecycle is uniformly hemimetabolous across the order — egg, ~5 nymphal instars, adult — which is what justifies declaring MetabolyTrait(Hemimetabolous) at the order node rather than at every constituent family.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('blattodea', 'Blattodea', 'ON_EOL', '413',
            'Cockroaches are flat brown insects that scurry away when you turn on the light. They have long feelers and can run very fast. Termites — the tiny insects that eat wood — are actually a special kind of cockroach that lives in big groups.',
            'Blattodea is the order that includes all cockroaches and termites. Most cockroaches are flat-bodied, fast-running scavengers with long antennae. They are hemimetabolous — their young look like small adults and grow by moulting, without a pupa stage. Termites were once placed in their own order (Isoptera), but scientists discovered that they evolved from within cockroaches, making them essentially social cockroaches that eat wood. There are about 4,600 cockroach species and 3,000 termite species.',
            'Order Blattodea — cockroaches and termites. Hemimetabolous; development is direct (egg → nymph → adult) with no pupal stage. The order is defined by the inclusion of Isoptera (termites) as an infraorder nested within Blattodea, rendering traditional "cockroaches" paraphyletic: cockroaches excluding termites do not form a clade. Termites are the sister group of Cryptocercus (wood-eating cockroaches), sharing hindgut flagellate symbionts for cellulose digestion. Cockroaches display generalist detritivory, nocturnal habit, and dorsoventrally flattened body form; termites are eusocial with caste differentiation.',
            'Order Blattodea — hemimetabolous Polyneoptera; sister to Mantodea within Dictyoptera. The nesting of Isoptera within Blattodea (Inward et al. 2007; Lo et al. 2000) is the textbook example of a ranked taxon (order Isoptera) being subsumed when phylogenetics reveals it as an internal clade. This node is the trait-bearing ancestor for hemimetabolous development in the cockroach lineage — distinct from the independent hemimetabolous condition in Hemiptera. Fossil record extends to the Carboniferous (~320 Ma); crown-group Blattodea diversified in the Mesozoic. The clade is a paraphyly-fixture node: "cockroach" is paraphyletic, "Blattodea" is monophyletic only because it includes termites.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('lepidoptera', 'Lepidoptera', 'ON_EOL', '747',
            'Butterflies and moths are insects with big wings covered in tiny coloured scales. The scales rub off like dust if you touch them. Caterpillars grow up to become butterflies and moths.',
            'Lepidoptera is the order of insects we call butterflies and moths. Their wings are covered with millions of overlapping flat scales, which give them their colours and patterns. Caterpillars (the larvae) eat leaves, while most adults sip nectar from flowers using a long coiled mouthpart called a proboscis. Butterflies are usually active during the day and have club-shaped antennae; most moths are active at night and have feathery or thread-like antennae.',
            'Order Lepidoptera contains approximately 180,000 described species across about 130 families, second only to Coleoptera in described insect diversity. Diagnostic features include wings covered in flat overlapping scales (modified setae), a coiled proboscis (haustellum) in most adults, and chewing mandibulate larvae. Larvae feed almost exclusively on plant tissues — Lepidoptera is the dominant herbivorous insect order on land and a primary driver of plant chemical defence evolution. Adults are nectar feeders or, in some lineages, non-feeding.',
            'Order Lepidoptera (Holometabola: Amphiesmenoptera, sister to Trichoptera) — earliest fossils from the Late Triassic (~200 Ma); major radiation tracks the rise of angiosperms in the Cretaceous. Major superfamilies relevant to the garden include Papilionoidea (butterflies and skippers — Papilionidae, Nymphalidae, Pieridae, Lycaenidae, Hesperiidae), Noctuoidea (owlet moths), Geometroidea (geometer moths), and Bombycoidea (silk moths, hawkmoths). Larval-host-plant specificity ranges from extreme monophagy (single host genus) to broad polyphagy; the host range distribution shapes most agricultural and conservation considerations involving the order.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('papilionoidea', 'Papilionoidea', 'ON_EOL', '854',
            'Butterflies are the insects with big colourful wings that fly during the day. They visit flowers in the garden and park, and their caterpillars munch on leaves. All the butterflies you see — swallowtails, whites, blues, brush-foots — belong to one big family group called Papilionoidea.',
            'Papilionoidea is the superfamily that contains all true butterflies — about 18,000 species worldwide. It includes the swallowtails (Papilionidae), whites and sulphurs (Pieridae), blues and coppers (Lycaenidae), brush-footed butterflies (Nymphalidae), and skippers (Hesperiidae). Unlike most moths, butterflies are active during the day, have club-tipped antennae, and usually rest with their wings held together above their backs.',
            'Superfamily Papilionoidea — the monophyletic butterfly clade within Obtectomera (Lepidoptera), containing approximately 18,000 described species across seven families: Papilionidae, Hedylidae, Hesperiidae, Pieridae, Lycaenidae, Riodinidae, and Nymphalidae. Molecular phylogenetics places Papilionidae + Hedylidae as the sister clade to the rest. Adults are characterised by knobbed antennae, diurnal activity (with few exceptions), and a lack of a frenulum wing-coupling mechanism. Larvae are overwhelmingly phytophagous, and host-plant co-evolution is a dominant theme in the radiation.',
            'Superfamily Papilionoidea — strongly supported monophyletic within Obtectomera; crown-group diversification linked to the mid-Cretaceous angiosperm radiation. Espeland et al. (2018) recovered Papilionidae + Hedylidae as sister to a clade comprising Hesperiidae + (Pieridae + (Lycaenidae + Riodinidae + Nymphalidae)). The superfamily corresponds to the traditional ''Rhopalocera'' in a restricted sense, excluding the formerly associated Castniidae. This node is the natural home for any trait shared by all butterflies but not moths — e.g. obligate diurnality, knobbed antennae — once trait declarations land in the consuming domain.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('papilionidae', 'Papilionidae', 'ON_EOL', '884',
            'Swallowtails are big colourful butterflies with little tails on their back wings, like a swallow bird. Many of them are yellow and black, and you can see them in the garden in summer.',
            'Papilionidae is the family of butterflies called swallowtails. They are usually large, brightly coloured, and most species have a thin tail-like extension on each hind wing. Pipevine Swallowtail, Western Tiger Swallowtail, and Anise Swallowtail are all members of this family. Swallowtail caterpillars have a strange defence: they can pop out a forked orange organ called an osmeterium that gives off a smelly chemical to scare off ants and birds.',
            'Family Papilionidae (Papilionoidea) — approximately 570 species worldwide, including the swallowtails, apollos, and birdwings. Adults are typically large butterflies; many have tailed hindwings, hence the common name. Caterpillars possess an eversible osmeterium — a Y-shaped gland behind the head that emits volatile terpenoids when disturbed — and several lineages sequester or synthesise host-plant chemical defences for use in all life stages. Larval host plants are taxonomically narrow within tribes: Troidini specialise on Aristolochiaceae, Papilionini on Rutaceae and Apiaceae, Parnassiini on Crassulaceae and Papaveraceae.',
            'Family Papilionidae — sister to Hedylidae within Papilionoidea; fossil record from the Eocene (~50 Ma). Subfamily structure: Baroniinae (monotypic, Mexican relict), Parnassiinae (apollos and festoons, Holarctic), and Papilioninae (true swallowtails and birdwings, cosmopolitan). The tribe Troidini contains the Battus philenor validation case for this kernel — its larval host-plant specialisation on Aristolochia (Aristolochiaceae) underlies its aristolochic-acid-based chemical defence and the Müllerian/Batesian mimicry rings that surround it (Spicebush Swallowtail, dark-morph female Tiger Swallowtail, Red-spotted Purple). The chemical defence is not a clade-level trait — it is restricted to a subset of Troidini and a few related Papilionidae — and is therefore left to the species-level record rather than declared on the family clade.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('apoidea', 'Apoidea', 'ON_EOL', '676',
            'Bees and some kinds of wasps belong to one big group. The wasps in this group are the ones that dig holes in the ground or in wood to make nests for their babies. The bees evolved from these wasps but switched from hunting insects to collecting pollen from flowers.',
            'Apoidea is the superfamily that includes all bees plus the apoid wasps — sand wasps, digger wasps, and other solitary hunting wasps that provision their nests with paralysed insects. There are about 30,000 species altogether. Bees evolved from within these wasps, switching from a carnivorous to a vegetarian diet by collecting pollen instead of prey. This means that "wasps" in this group are not a real evolutionary group — bees are just pollen-collecting wasps.',
            'Superfamily Apoidea (Hymenoptera: Aculeata) — apoid wasps and bees, approximately 30,000 species. The traditional families Crabronidae, Sphecidae, and related wasp lineages are paraphyletic with respect to Anthophila (bees): bees arose from within the spheciform wasps. Diagnostic features of the superfamily include a slender petiole (propodeum), specialised foretarsal grooming structures, and (in bees) branched body hairs for pollen collection. EOL:676. No Linnaean rank above family is formally recognised between Apoidea and Aculeata.',
            'Superfamily Apoidea — paraphyletic wasp grade + monophyletic bee clade (Anthophila). Molecular phylogenetics (Sann et al. 2018; Peters et al. 2017) place bees as sister to a subset of Crabronidae (Pemphredoninae or Ammoplanina), rendering Crabronidae and Sphecidae s.l. paraphyletic. The superfamily has no Linnaean rank above family — it sits between family and order in the hierarchy without a rankable name. Crown-group origin in the mid-Cretaceous, coincident with the angiosperm radiation that enabled the pollen-provisioning transition. This node demonstrates that meaningful evolutionary groups often have no corresponding rank in the Linnaean system.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('anthophila', 'Anthophila', 'ON_EOL', '95037',
            'Bees are fuzzy flying insects that visit flowers to collect pollen and nectar. They carry pollen from flower to flower, helping plants make seeds and fruit. Honeybees live in hives, but most bees live alone in tiny holes in the ground or in wood.',
            'Anthophila is the clade that contains all bees — about 20,000 species worldwide. Unlike their wasp ancestors, bees are vegetarian: they collect pollen and nectar from flowers to feed their young. Their bodies are covered in branched hairs that trap pollen grains. Most bees are solitary — each female makes her own nest — but honeybees and bumblebees live in social colonies. Bees evolved from within the hunting wasps of Apoidea and have no formal Linnaean rank of their own.',
            'Clade Anthophila (Apoidea) — all bees, approximately 20,000 described species across seven families: Andrenidae, Apidae, Colletidae, Halictidae, Megachilidae, Melittidae, and Stenotritidae. The clade is defined by the transition from predatory provisioning (paralysed arthropod prey) to pollen provisioning — a single evolutionary origin. Morphological synapomorphies include branched (plumose) body hairs and specialised pollen-transport structures (scopa or corbicula). Anthophila corresponds to no formal Linnaean rank between family and superfamily.',
            'Clade Anthophila — monophyletic, nested within paraphyletic apoid wasps. Single origin of pollen provisioning from a crabronid-grade ancestor (likely Pemphredoninae or Ammoplanina; Sann et al. 2018). Crown-group diversification mid-Cretaceous (~100 Ma), tightly linked to angiosperm diversification. The clade has no Linnaean rank: it is not a family, superfamily, or infraorder — it is simply "all bees," a monophyletic group without a rank assignment. This makes it the strongest clade ≠ rank case in this kernel: a universally recognised, ecologically dominant clade that the Linnaean system cannot name at any level. Trait attachment point for pollen provisioning, plumose setae, and floral constancy.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('arachnida', 'Arachnida', 'ON_EOL', '165',
            'Arachnids are little animals with eight legs and a body in two pieces. They have no wings and no antennae. Spiders are arachnids, and so are daddy longlegs, mites, ticks and scorpions.',
            'Arachnida is the part of the arthropod tree that has eight legs and a body split into two parts: a front part called the cephalothorax, which carries the legs and the mouthparts, and a rear part called the abdomen. Arachnids have no antennae and never have wings. Instead of jaws they have a pair of small fang-like or pincer-like mouthparts called chelicerae. Spiders, harvestmen, mites, ticks, scorpions and pseudoscorpions are all arachnids. A young spider hatches looking like a tiny adult and simply grows, shedding its skin as it does; it does not change through a pupa. Spiders are not insects — they are arachnids, with a different body plan.',
            'Class Arachnida is a major clade of chelicerate arthropods, with over 100,000 described species. Diagnostic features include a two-tagma body (prosoma, or cephalothorax, and opisthosoma, or abdomen), four pairs of walking legs, no antennae, no wings, and a pair of chelicerae in front of a pair of pedipalps. Most are predators of small animals; the mites and ticks include many parasites and detritivores. Development is direct: spiders and their relatives hatch as small versions of the adult and grow by moulting, with no larval or pupal stage of the insect kind. Orders include Araneae (spiders), Opiliones (harvestmen), Scorpiones (scorpions), Pseudoscorpiones (pseudoscorpions) and the Acari (mites and ticks).',
            'Class Arachnida within Chelicerata, in Arthropoda — a sister lineage to Insecta, not an ancestor of it: the two share the arthropod body plan and nothing closer. Arachnids are the terrestrial chelicerates, with book lungs or tracheae, malpighian tubules or coxal glands for excretion, and external digestion followed by fluid feeding. Early fossil scorpions are Silurian, and the terrestrial radiation is well documented by the Devonian Rhynie chert. Ordinal relationships within the class, and whether the Acari are monophyletic, remain debated. This kernel records the class as a single node under Arthropoda and leaves the orders to the arachnids domain''s own rank chain, because arachnids carry no clade-attached traits yet — in particular no life-stage trait, as development is direct.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('plantae', 'Plantae', 'ON_EOL', '42430800',
            'Grass, flowers, trees, and moss are all plants. They stay in one place and make their own food out of sunlight. Every plant belongs to one big group called Plantae.',
            'Plantae is the plant kingdom. Plants are living things that stay rooted in one spot, have green parts that catch sunlight, and use that light to build their own sugary food — a trick called photosynthesis. Mosses, ferns, pine trees, and flowering plants are all part of Plantae.',
            'Kingdom Plantae contains the land plants and their closest green-algal relatives: multicellular photosynthetic eukaryotes whose chloroplasts descend from an ancient captured cyanobacterium. Plants build their bodies from cellulose cell walls and, in most lineages, move water through specialised vascular tissue. The kingdom spans mosses, ferns, gymnosperms such as conifers, and the flowering plants.',
            'Kingdom Plantae — the embryophyte clade together with the charophyte green algae, united by primary plastids from a single cyanobacterial endosymbiosis and by chlorophyll a + b. This node is the plant-side entry point that rejoins the animal lineage at Eukaryota; the intermediate grades (Viridiplantae, Streptophyta, Embryophyta, Tracheophyta, Spermatophyta) are collapsed here and the kernel adds them only when a catalogued taxon demands the finer resolution. Photosynthesis is the trait a plants consumer would declare at or below this node; the kernel itself holds none.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('angiosperms', 'Angiosperms', 'ON_EOL', '282',
            'Plants that grow flowers and make seeds tucked inside a fruit are called flowering plants. Apples, roses, grass, and oak trees are all flowering plants.',
            'Angiosperms are the flowering plants — the most common plants around us. They make flowers, and their seeds grow inside a protective fruit, like an apple, a bean pod, or a tomato. Almost every plant in a garden or a meadow is an angiosperm.',
            'Angiosperms, the flowering plants, are seed plants whose seeds develop enclosed inside a carpel that ripens into a fruit. Their defining features are flowers, double fertilisation that produces a nutrient tissue called endosperm, and efficient water-conducting vessels. With roughly 300,000 species they dominate most land plant communities on Earth.',
            'Angiospermae (Magnoliophyta) — crown-group flowering plants, sister to the extant gymnosperms within seed plants. Synapomorphies include the carpel enclosing the ovules, double fertilisation yielding triploid endosperm, sieve-tube/companion-cell phloem, and (broadly) vessel elements. The APG IV backbone divides the crown into the ANA grade, magnoliids, monocots, and eudicots; this node is the parent of the three subclades the catalog reaches — magnoliids, monocots, and eudicots. Its parent is Plantae in the collapsed kernel tree.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('magnoliids', 'Magnoliids', 'ON_EOL', '47105706',
            'Some flowering plants are a very old kind, like the pipevine that climbs in shady spots. These old-fashioned flowering plants are called magnoliids.',
            'Magnoliids are one of the oldest branches of the flowering-plant family. They include magnolias, bay laurel, black pepper, and the pipevine. Their flowers often have parts in threes and follow an older plan than the flowers of daisies or roses.',
            'Magnoliids are a lineage of about 10,000 flowering-plant species that branched off before the split between monocots and eudicots. Members — magnolias, laurels, the peppers and pipevines of Piperales — typically have floral parts in multiples of three and pollen with a single furrow, features they share with monocots but not with eudicots.',
            'Magnoliidae (magnoliids sensu APG IV) — a clade of four orders (Canellales, Piperales, Laurales, Magnoliales) recovered outside the monocot + eudicot node. Plesiomorphically trimerous, often spirally arranged floral organs and monosulcate pollen. In the Oak Vista catalog this node places Piperales — Aristolochia californica, the California pipevine and larval host of Battus philenor. The placement is the correct current answer even though magnoliids and angiosperms above it carry no Linnaean rank.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('monocots', 'Monocots', 'ON_EOL', '8772139',
            'Grasses, lilies, and onions are plants whose baby leaf comes up as a single blade. These are called monocots.',
            'Monocots are flowering plants that sprout with just one seed-leaf. You can often spot them by their long, narrow leaves with parallel lines running down them, and by flower parts that come in threes. Grasses, corn, lilies, palms, and onions are all monocots.',
            'Monocots (Monocotyledons) are flowering plants defined by a single embryonic seed-leaf. They usually have parallel-veined leaves, floral parts in multiples of three, vascular bundles scattered through the stem, and fibrous roots. Grasses, sedges, orchids, palms, and lilies make up this clade of roughly 70,000 species.',
            'Monocotyledoneae — a strongly supported clade nested within angiosperms, sister to the eudicot lineage in most topologies. Synapomorphies include a single cotyledon, retained monosulcate pollen, sympodial growth, an atactostele, and loss of the bifacial vascular cambium (hence no conventional secondary woody growth). The catalog reaches this lineage through its subclade commelinids; monocots is retained as the parent node on that walk. Its parent is Angiosperms.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('eudicots', 'Eudicots', 'ON_EOL', '283',
            'Most flowers you know — roses, sunflowers, beans — come from plants called eudicots. Their sprouts open with two little seed-leaves.',
            'Eudicots are the largest group of flowering plants. They usually sprout with two seed-leaves, have leaves with a branching network of veins, and flower parts in fours or fives. Roses, beans, oaks, sunflowers, and tomatoes are all eudicots.',
            'Eudicots, the "true dicots," are flowering plants united by pollen grains with three furrows (tricolpate pollen). They typically show net-veined leaves, floral parts in fours or fives, a taproot, and a ring of vascular bundles with a cambium that allows woody growth. About three-quarters of all flowering-plant species are eudicots.',
            'Eudicotyledoneae (Tricolpatae) — a clade defined by the synapomorphy of triaperturate (tricolpate or derived) pollen, distinguishing it from the monosulcate condition of monocots and magnoliids. APG coined the name precisely because the traditional "dicots" is paraphyletic: it lumped the eudicots together with the magnoliids and the ANA grade. This node is the parent of the two core-eudicot subclades the catalog reaches — superrosids and superasterids — and the teaching anchor for why "dicots" is not a real group. Its parent is Angiosperms.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('superrosids', 'Superrosids', 'ON_EOL', '47107716',
            'Roses, beans, and their many cousins belong to a big plant group called superrosids.',
            'Superrosids are a large branch of eudicots that contains the rosids plus a few smaller groups. Most of the fruit and nut trees people grow — apples, peaches, cherries — sit somewhere inside this branch.',
            'Superrosids are a clade of core eudicots made up of the large rosid group together with the order Saxifragales. They form one of the two great divisions of the core eudicots, the other being the superasterids. The name gathers an enormous diversity of trees, shrubs, and herbs.',
            'Superrosidae — the rosid clade plus Saxifragales, recovered as sister to the superasterids within the core eudicots (Pentapetalae). Retained as an explicit node because it, with superasterids, frames the core-eudicot bifurcation that a naturalist needs to read a eudicot''s placement; in the catalog it is a pass-through parent above rosids. Intermediate grades (core eudicots, Pentapetalae) are collapsed unless a later catalog needs them. Its parent is Eudicots.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('rosids', 'Rosids', 'ON_EOL', '47107717',
            'Apple trees, roses, and pea plants are all rosids.',
            'Rosids are a huge group of eudicots. They include roses and their relatives, bean plants, oaks, maples, and most of the trees in a temperate forest. Many of our orchard fruits are rosids.',
            'Rosids are one of the largest clades of flowering plants, holding roughly a quarter of all angiosperm species. They divide into two big groups — the fabids and the malvids. Rosids include legumes, roses, oaks, willows, citrus, and mallows, and many are woody or form nitrogen-fixing partnerships with soil bacteria.',
            'Rosidae (rosids) — a core-eudicot clade sister to Vitales within superrosids, comprising the fabid (eurosids I) and malvid (eurosids II) subclades. Broadly characterised by ellagic acid, by mycorrhizal and rhizobial/actinorhizal nitrogen-fixing symbioses concentrated in the fabid "nitrogen-fixing clade," and by a frequent woody habit. The catalog reaches both daughter clades; rosids is their shared parent. Its parent is Superrosids.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('superasterids', 'Superasterids', 'ON_EOL', '47127779',
            'Carnations and daisies belong to a big plant group called superasterids.',
            'Superasterids are a large branch of eudicots that holds the asterids — like daisies and mints — plus a few other groups such as the carnation family. It is the branch that explains why a carnation is a eudicot but neither a rosid nor an asterid.',
            'Superasterids are one of the two great divisions of the core eudicots, sister to the superrosids. They contain the asterids together with several orders — most notably Caryophyllales (carnations, cacti, beets) — that sit outside the asterids proper. This is why Dianthus, a carnation, is placed here rather than among the asterids.',
            'Superasteridae — core-eudicot clade comprising the asterids plus Caryophyllales, Santalales, Berberidopsidales, and Gunnerales, sister to the superrosids within Pentapetalae. In the catalog superasterids is the placement for Caryophyllales (Dianthus) — the "neither rosid nor asterid" case that makes this node pedagogically load-bearing. Its parent is Eudicots.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('asterids', 'Asterids', 'ON_EOL', '2515513',
            'Daisies, tomatoes, mint, and persimmons are asterids.',
            'Asterids are a big group of flowering plants inside the superasterids. They include daisies and sunflowers, tomatoes and potatoes, mints and sages, and coffee. Their petals are usually joined together into a tube or a cup.',
            'Asterids are a clade of eudicots making up about a third of all flowering-plant species. Most have petals fused into a tube and, often, four or five stamens. The group divides into the lamiids (mints, tomatoes, coffee) and the campanulids (dill, sunflowers, hollies), with Ericales as an early-branching lineage.',
            'Asteridae (asterids) — a superasterid clade broadly synapomorphic for sympetaly (a fused corolla), epipetalous stamens equal in number to the corolla lobes, and iridoid chemistry. It comprises a basal grade (Cornales, Ericales) plus the core asterids, which split into the lamiids (euasterids I) and campanulids (euasterids II). The catalog reaches asterids through both core subclades; asterids is retained as their shared parent. Its parent is Superasterids.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('fabids', 'Fabids', 'BETWEEN_RUNGS', '47107717',
            'Clover, peaches, figs, and passionflowers are all fabids.',
            'Fabids are one of the two halves of the rosids. They include the pea and bean family (like clover), the rose family (peaches, apples, cherries), figs, and passionflowers. Many fabids can take nitrogen from the air with the help of tiny bacteria in their roots.',
            'Fabids (eurosids I) are a rosid subclade containing the orders Fabales, Rosales, Malpighiales, and their relatives. This clade holds the "nitrogen-fixing clade," where partnerships with nitrogen-fixing bacteria evolved most readily. Legumes (Fabales), roses and figs (Rosales), and willows and passionflowers (Malpighiales) are all fabids.',
            'Fabidae (fabids / eurosids I) — the rosid subclade bearing the nitrogen-fixing clade, comprising Fabales, Rosales, Cucurbitales, and Fagales together with the COM clade (Celastrales, Oxalidales, Malpighiales). In the catalog fabids places three orders: Rosales (Prunus, Pyrus, Ficus), Fabales (Trifolium), and Malpighiales (Passiflora edulis). Its parent is Rosids.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('malvids', 'Malvids', 'BETWEEN_RUNGS', '47107717',
            'Scented geraniums, oranges, and pineapple guava are malvids.',
            'Malvids are the other half of the rosids. They include the mallow family, the citrus and orange group, mustards and cabbages, and scented geraniums. Many malvids make sharp-smelling oils or spicy, mustardy chemicals.',
            'Malvids (eurosids II) are the rosid subclade containing Malvales (mallows), Brassicales (mustards and cabbages), Sapindales (citrus and maples), Myrtales, and Geraniales. Many produce glucosinolates or aromatic terpene oils. Citrus, cabbage, and cotton are familiar malvids.',
            'Malvidae (malvids / eurosids II) — rosid subclade comprising Geraniales, Myrtales, Crossosomatales, Picramniales, Sapindales, Huerteales, Malvales, and Brassicales. Chemically notable for glucosinolate biosynthesis in Brassicales and for diverse terpenoid oils. The catalog places three orders here: Geraniales (Pelargonium), Sapindales (Citrus), and Brassicales (Lobularia). Its parent is Rosids.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('lamiids', 'Lamiids', 'BETWEEN_RUNGS', '2515513',
            'Tomatoes, mint, sage, and borage are lamiids.',
            'Lamiids are one half of the asterids. They include the mint and sage family, tomatoes and nightshades, borage, and coffee. Many lamiids have square stems or strongly scented leaves.',
            'Lamiids (euasterids I) are an asterid subclade containing Lamiales (mints, sages), Solanales (tomatoes, nightshades), Boraginales (borage), Gentianales (coffee), and Garryales. They often bear opposite leaves and flowers with fused, two-lipped corollas, and are rich in alkaloids and aromatic oils.',
            'Lamiidae (lamiids / euasterids I) — core-asterid clade comprising Lamiales, Solanales, Boraginales, Gentianales, Garryales, Vahliales, and Icacinales, broadly marked by opposite leaves, decussate phyllotaxy, and frequent zygomorphy. In the catalog lamiids places three orders: Solanales (Solanum lycopersicum), Lamiales (Thymus, Salvia), and Boraginales (Borago). Its parent is Asterids.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('campanulids', 'Campanulids', 'BETWEEN_RUNGS', '2515513',
            'Dill and its cousins are campanulids.',
            'Campanulids are the other half of the asterids. They include the carrot and dill family, the daisy and sunflower family, hollies, and bellflowers. Many carry their tiny flowers packed together in clusters or flat-topped heads.',
            'Campanulids (euasterids II) are an asterid subclade containing Apiales (carrots, dill, celery), Asterales (daisies, sunflowers), Dipsacales (honeysuckles), and Aquifoliales (hollies). Many produce aromatic seeds and umbrella-shaped flower clusters called umbels, or dense flower heads.',
            'Campanulidae (campanulids / euasterids II) — core-asterid clade comprising Aquifoliales, Escalloniales, Asterales, Bruniales, Paracryphiales, Dipsacales, and Apiales. In the catalog campanulids places Apiales — Anethum, dill. Its parent is Asterids.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('commelinids', 'Commelinids', 'BETWEEN_RUNGS', '8772139',
            'Grasses like the ones in a lawn belong to a group of monocots called commelinids.',
            'Commelinids are a group of monocots that includes the grasses, sedges, palms, gingers, and bananas. Grasses — which feed much of the world as wheat, rice, and corn — are the biggest part of this group.',
            'Commelinids are the clade of monocots whose cell walls hold distinctive ferulic-acid compounds that glow under ultraviolet light. The group unites the grasses and sedges (Poales), the palms (Arecales), the gingers and bananas (Zingiberales), and Commelinales. Poales, and the grasses in particular, is its ecologically and economically dominant order.',
            'Commelinidae (commelinids) — a monocot clade marked by UV-fluorescent ferulic and coumaric acids cross-linking the primary cell wall, and largely by starchy rather than oily endosperm. Comprises Poales, Arecales, Zingiberales, Commelinales, and Dasypogonaceae. The Oak Vista catalog places Poales here — Festuca, the tall fescue turf grass. Its parent is Monocots.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('drosophilinae', 'Drosophilinae', 'BETWEEN_RUNGS', '462',
            'Fruit flies are tiny flies you sometimes see buzzing around ripe bananas and other fruit on the kitchen counter. Scientists study them because they grow up very fast and teach us how living things work.',
            'Drosophilinae is a subfamily of small flies called pomace flies or vinegar flies — the ones you see hovering around overripe fruit. The most famous member is Drosophila melanogaster, the tiny fly scientists have studied for over a hundred years to understand genetics and how bodies develop. There are about 4,000 species of drosophilines, living on every continent except Antarctica, and they feed on yeasts growing on decaying fruit, sap, and fungi.',
            'Subfamily Drosophilinae (Diptera: Drosophilidae) — the largest subfamily of pomace flies, containing roughly 4,000 species including the paraphyletic genus Drosophila. Members breed on fermenting substrates — decaying fruit, sap fluxes, fungi — and feed primarily on associated yeasts. The traditional genus Drosophila is paraphyletic: molecular phylogenetics reveals that multiple distinct lineages (e.g. the Hawaiian Idiomyia radiation, Scaptomyza, Zaprionus) are embedded within it. This subfamily node represents the containing crown clade for that paraphyletic assemblage.',
            'Subfamily Drosophilinae — crown clade for the paraphyletic genus Drosophila and its embedded lineages. van der Linde et al. (2010) and subsequent genomic analyses confirm massive paraphyly: Scaptomyza (leaf-mining flies), the Hawaiian Drosophila + Idiomyia radiation (~1,000 spp.), and Zaprionus all nest within Drosophila sensu lato. The ICZN Case 3407 petition to conserve melanogaster in Drosophila (by redefining the type species) was not approved, leaving D. funebris as the type; the subgenus Sophophora (containing melanogaster) is therefore nomenclaturally distinct from Drosophila sensu stricto. This node is the trait-bearing ancestor for pomace-fly ecology without committing to a particular genus-level resolution of the paraphyly.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('sophophora', 'Sophophora', 'BETWEEN_RUNGS', '46807741',
            'There is one very special tiny fruit fly that scientists have studied more than almost any other animal. It has helped us learn how our eyes, hearts, and brains are built. It belongs to a small group of related flies called Sophophora.',
            'Sophophora is a subgenus — a smaller group within the pomace flies — that contains Drosophila melanogaster, the world''s most studied insect. Scientists call it the "lab fruit fly." By studying its genetics for over a century, we''ve learned how genes control eye colour, body plans, and even behaviour. Sophophora flies are found worldwide and are closely related to, but distinct from, the subgroup that contains the "type" fruit fly, D. funebris.',
            'Subgenus Sophophora (Drosophilinae) — contains D. melanogaster and approximately 330 described species. Melanogaster is the preeminent genetic model organism: the first animal to have a gene mapped to a chromosome (Morgan 1910), and the basis for foundational work in developmental genetics, neurobiology, and ageing. Under current ICZN rules (Case 3407 context), melanogaster does not reside in Drosophila sensu stricto because the type species D. funebris anchors the name to a different clade. Sophophora is therefore far from the nominal subgenus despite its overwhelming prominence in the literature.',
            'Subgenus Sophophora Sturtevant 1939 — the melanogaster species group and allies. Crown-group divergence in the Palaeogene; the melanogaster subgroup radiated in sub-Saharan Africa in the late Miocene. ICZN Case 3407 (Drosophila vs. Sophophora) proposed conserving the name Drosophila for the melanogaster clade by suppressing the type fixation of D. funebris; the Commission declined (Opinion 2245, 2010 — though deliberations remain contested). This clade node exists to anchor the model-organism lineage independently of the unresolved nomenclatural status, allowing downstream trait declarations (e.g. cosmopolitan synanthropy, vinegar-substrate ecology) to attach here without implying genus-rank identity.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('drosophila-sensu-stricto', 'Drosophila sensu stricto', 'BETWEEN_RUNGS', '46807741',
            'This is the group of tiny fruit flies that keeps the official name "Drosophila" — the real, original Drosophila. It includes the very first fly scientists named Drosophila, called D. funebris, which you might find near compost bins.',
            'Drosophila sensu stricto means "Drosophila in the strict sense" — it is the subgenus that contains the type species D. funebris, the fly that was originally given the name Drosophila back in 1787. Under naming rules, whichever group contains the original type species gets to keep the name. So even though the famous lab fruit fly (D. melanogaster) is more well-known, it actually belongs to a different subgroup called Sophophora, not to the "true" Drosophila.',
            'Drosophila sensu stricto — the subgenus containing the type species D. funebris Fabricius 1787, which fixes the name Drosophila to this clade under ICZN nomenclatural rules. The subgenus is much less studied than the melanogaster group (Sophophora), but it is the nomenclatural anchor: D. funebris was the species on which Fallén (1823) based the genus, and principle of typification means the genus name follows the type. ICZN Case 3407 sought to overturn this by conserving melanogaster as the type; the proposal was not accepted.',
            'Drosophila sensu stricto — nominal subgenus containing D. funebris (type species of Drosophila Fallén 1823). Under ICZN Art. 61.2, the genus-group name is permanently attached to its type species; the massive paraphyly of Drosophila sensu lato means that if the genus is split, only the funebris clade retains the name Drosophila. O''Grady & DeSalle (2018) proposed a comprehensive reclassification elevating most subgenera to genus rank; adoption remains partial across the community. This clade node records the ICZN-correct interpretation — Drosophila = funebris group — independently of whether the community adopts the split. It is the strongest case in this kernel of clade ≠ colloquial usage.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('troidini', 'Troidini', 'BETWEEN_RUNGS', '884',
            'Pipevine swallowtails are dark butterflies that eat a plant called pipevine when they are caterpillars. The plant makes them taste bad, so birds learn to leave them alone. Other butterflies copy their dark colour to trick birds into thinking they taste bad too.',
            'Troidini is a tribe of about 135 swallowtail species often called pipevine swallowtails or birdwings. Their caterpillars feed on Aristolochiaceae (pipevine) plants and store the plant''s toxic aristolochic acids in their bodies, making them poisonous to predators throughout their lives. Because they are toxic, many other non-toxic butterflies have evolved to look like them — a survival strategy called mimicry.',
            'Tribe Troidini (Papilionidae: Papilioninae) — approximately 135 species of pharmacophagous swallowtails that sequester aristolochic acids from their larval host plants in Aristolochiaceae. The sequestered toxins provide chemical defence against vertebrate predators across all life stages, and Troidini species serve as models in both Müllerian and Batesian mimicry complexes. Includes the genera Battus, Atrophaneura, Pachliopta, Troides (birdwings), and Ornithoptera (Queen Alexandra''s birdwing — largest butterfly).',
            'Tribe Troidini — pharmacophagous clade within Papilioninae; monophyly well-supported by molecular data (Condamine et al. 2012). Larval specialisation on Aristolochiaceae and sequestration of aristolochic acids is the defining synapomorphy at the ecological level. Battus philenor (Pipevine Swallowtail) is the validation case for this kernel — its chemical defence underlies the Müllerian/Batesian mimicry ring involving Spicebush Swallowtail (Papilio troilus), dark-morph female Tiger Swallowtail (P. glaucus), and Red-spotted Purple (Limenitis arthemis astyanax). The tribe-level placement is a trait-bearing node for pharmacophagy, distinct from the family-level osmeterium defence.');
    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES ('termitoidae', 'Termitoidae', 'BETWEEN_RUNGS', '679',
            'Termites are tiny pale insects that live together in huge families, sometimes millions in one nest. They eat wood from the inside, and some build enormous mud towers taller than a grown-up. Even though people sometimes call them "white ants," they are actually related to cockroaches, not ants.',
            'Termitoidae is the clade containing all termites — about 3,000 species of eusocial insects that evolved from wood-eating cockroaches. They live in colonies with a queen, king, workers, and soldiers, and they digest wood with the help of tiny microbes in their guts. Termites were once given their own order (Isoptera), but DNA evidence showed they are actually nested inside the cockroach order Blattodea — making them, in effect, social cockroaches.',
            'Epifamily Termitoidae (Blattodea) — approximately 3,000 described species of eusocial cockroaches, formerly classified as order Isoptera. Eusociality in Termitoidae is independent of Hymenoptera: termites are diploid, and caste determination is primarily environmental rather than haplodiploidy-based. Diagnostic features include worker and soldier castes, lignocellulose digestion via hindgut flagellate or fungal symbionts (Termitomyces in Macrotermitinae), and elaborate nest architecture. Sister to Cryptocercus within Blattodea.',
            'Epifamily Termitoidae — former order Isoptera, now an infraordinal clade within Blattodea. Monophyly strongly supported; sister to Cryptocercus (Lo et al. 2000; Inward et al. 2007), with which it shares cellulolytic hindgut flagellates (Hypermastigida, Oxymonadida). Crown-group divergence in the Early Cretaceous (~130 Ma). This clade is a sub-ordinal trait example: eusociality and lignocellulose mutualism originated here, not at the Blattodea level. It demonstrates that trait-bearing nodes need not correspond to Linnaean ranks — Termitoidae has no formal rank in ICZN, yet it is the correct attachment point for the eusociality trait in this lineage.');

    INSERT INTO clade_lower_boundary (clade_id, eol_node)
    SELECT id, lower_node FROM clade, (VALUES ('4276'), ('4188'), ('4385')) AS lower_nodes (lower_node)
    WHERE name = 'fabids';
    INSERT INTO clade_lower_boundary (clade_id, eol_node)
    SELECT id, lower_node FROM clade, (VALUES ('4207'), ('284'), ('4311')) AS lower_nodes (lower_node)
    WHERE name = 'malvids';
    INSERT INTO clade_lower_boundary (clade_id, eol_node)
    SELECT id, lower_node FROM clade, (VALUES ('6349111'), ('4300'), ('4430')) AS lower_nodes (lower_node)
    WHERE name = 'lamiids';
    INSERT INTO clade_lower_boundary (clade_id, eol_node)
    SELECT id, lower_node FROM clade, (VALUES ('4199'), ('4205')) AS lower_nodes (lower_node)
    WHERE name = 'campanulids';
    INSERT INTO clade_lower_boundary (clade_id, eol_node)
    SELECT id, lower_node FROM clade, (VALUES ('4075')) AS lower_nodes (lower_node)
    WHERE name = 'commelinids';
    INSERT INTO clade_lower_boundary (clade_id, eol_node)
    SELECT id, lower_node FROM clade, (VALUES ('46807741')) AS lower_nodes (lower_node)
    WHERE name = 'drosophilinae';
    INSERT INTO clade_lower_boundary (clade_id, eol_node)
    SELECT id, lower_node FROM clade, (VALUES ('733739')) AS lower_nodes (lower_node)
    WHERE name = 'sophophora';
    INSERT INTO clade_lower_boundary (clade_id, eol_node)
    SELECT id, lower_node FROM clade, (VALUES ('733824')) AS lower_nodes (lower_node)
    WHERE name = 'drosophila-sensu-stricto';
    INSERT INTO clade_lower_boundary (clade_id, eol_node)
    SELECT id, lower_node FROM clade, (VALUES ('46947847')) AS lower_nodes (lower_node)
    WHERE name = 'troidini';
    INSERT INTO clade_lower_boundary (clade_id, eol_node)
    SELECT id, lower_node FROM clade, (VALUES ('744')) AS lower_nodes (lower_node)
    WHERE name = 'termitoidae';

    INSERT INTO clade_reference (id, clade_id, citation_name)
    SELECT '01a2573d-d600-7c1a-8d00-000000000001'::UUID, id, 'apg-iv-2016' FROM clade WHERE name = 'fabids';
    INSERT INTO clade_reference (id, clade_id, citation_name)
    SELECT '01a2573d-d600-7c1a-8d00-000000000002'::UUID, id, 'apg-iv-2016' FROM clade WHERE name = 'malvids';
    INSERT INTO clade_reference (id, clade_id, citation_name)
    SELECT '01a2573d-d600-7c1a-8d00-000000000003'::UUID, id, 'apg-iv-2016' FROM clade WHERE name = 'lamiids';
    INSERT INTO clade_reference (id, clade_id, citation_name)
    SELECT '01a2573d-d600-7c1a-8d00-000000000004'::UUID, id, 'apg-iv-2016' FROM clade WHERE name = 'campanulids';
    INSERT INTO clade_reference (id, clade_id, citation_name)
    SELECT '01a2573d-d600-7c1a-8d00-000000000005'::UUID, id, 'apg-iv-2016' FROM clade WHERE name = 'commelinids';
    INSERT INTO clade_reference (id, clade_id, citation_name)
    SELECT '01a2573d-d600-7c1a-8d00-000000000006'::UUID, id, 'finet-2021-drosophyla' FROM clade WHERE name = 'drosophilinae';
    INSERT INTO clade_reference (id, clade_id, citation_name)
    SELECT '01a2573d-d600-7c1a-8d00-000000000007'::UUID, id, 'finet-2021-drosophyla' FROM clade WHERE name = 'sophophora';
    INSERT INTO clade_reference (id, clade_id, citation_name)
    SELECT '01a2573d-d600-7c1a-8d00-000000000008'::UUID, id, 'finet-2021-drosophyla' FROM clade WHERE name = 'drosophila-sensu-stricto';
    INSERT INTO clade_reference (id, clade_id, citation_name)
    SELECT '01a2573d-d600-7c1a-8d00-000000000009'::UUID, id, 'silva-brandao-2005-troidini' FROM clade WHERE name = 'troidini';
    INSERT INTO clade_reference (id, clade_id, citation_name)
    SELECT '01a2573d-d600-7c1a-8d00-00000000000a'::UUID, id, 'eggleton-2007-termitoidae' FROM clade WHERE name = 'termitoidae';

    RAISE NOTICE 'added % clades, % lower boundaries, % references',
        (SELECT count(*) FROM clade), (SELECT count(*) FROM clade_lower_boundary), (SELECT count(*) FROM clade_reference);
END
$clades$;
