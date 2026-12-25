import type { RelationshipView } from '../index';

/**
 * A real answer of `GET /api/v1/graph?focus=plants/aristolochia-californica`, recorded once from the app's
 * mock-data profile. `satisfies` makes a schema change that breaks it fail `npm run check`.
 */
export const pipevine = {
	"focus": "plants/aristolochia-californica",
	"nodes": [
		{
			"id": "plants/aristolochia-californica",
			"kind": "plant",
			"kindLabel": "Plant",
			"label": "California Dutchman's pipe",
			"scientificName": "Aristolochia californica",
			"description": {
				"preschool": "California Pipevine is a climbing vine with heart-shaped leaves and funny little curved flowers that look like bent pipes. It is the only plant that a very special butterfly called the Pipevine Swallowtail will lay her eggs on, so its caterpillars can only live here. We never spray anything near it.",
				"elementary": "California Pipevine is a native vine that grows along our fence. Its strange pipe-shaped flowers are pollinated by tiny gnats that get briefly trapped inside and dusted with pollen before escaping. The Pipevine Swallowtail butterfly will only lay her eggs on this plant — the caterpillars eat the leaves and absorb toxins from them that make the adult butterflies poisonous to birds. Without this vine, there would be no Pipevine Swallowtails in the garden.",
				"secondary": "Aristolochia californica is a deciduous vine native to the Coast Ranges and Sacramento foothills. Its zygomorphic flowers emit a carrion-like scent that attracts small Diptera, which become temporarily trapped in the floral tube, contact the anthers or stigma, and exit through the wilting corolla — a deceptive pollination mechanism common in the family.\n\nPipevine Swallowtail (Battus philenor) is an obligate specialist on Aristolochia; larvae sequester aristolochic acids that render both caterpillars and adults unpalatable to vertebrate predators.\n\nThis chemical defence is mimicked by several co-occurring butterfly species (Spicebush Swallowtail, Black Swallowtail). CRITICAL management constraint: no pesticide application of any kind within the flight range of this plant while larvae or eggs are present.",
				"university": "Aristolochia californica (Torr.) — the sole California endemic in a pantropical genus of ~500 species. Produces aristolochic acids (AAs), nitrophenanthrene carboxylic acids that are potent nephrotoxins and carcinogens but function as larval sequestration targets for Battus philenor (Papilionidae: Troidinae). The obligate trophic specialisation is absolute — no other Aristolochia species sustains stable Pacific Coast Pipevine Swallowtail populations. In the garden, the vine is established on the back fence trellis; the population supports first-flight adults from March and a continuous larval cohort through October. Management constraint is non-negotiable: aristolochic acid sequestration requires intact larval feeding; any pesticide exposure (including Bt, spinosad, pyrethrin, or insecticidal soap) directed at the plant or surrounding foliage during the larval window constitutes an irreversible ecological intervention that eliminates the breeding cohort."
			},
			"known": true,
			"focusable": true,
			"url": "/plants/aristolochia-californica",
			"photo": "019b2a00-2002-7000-8000-000000002002"
		},
		{
			"id": "insects/battus-philenor",
			"kind": "insect",
			"kindLabel": "Insect",
			"label": "Pipevine Swallowtail",
			"scientificName": "Battus philenor",
			"description": {
				"preschool": "The Pipevine Swallowtail is a beautiful dark butterfly with blue and green shining wings. Its caterpillars only eat one special plant — the California Pipevine. We found their eggs on our Pipevine plant in April! We must never spray anything on the Pipevine because it would hurt these special butterflies.",
				"elementary": "The Pipevine Swallowtail is one of the most beautiful butterflies in California. It has dark wings that shine blue and green in the light. The caterpillars can only survive by eating California Pipevine leaves — no other plant will do. We found Pipevine Swallowtail eggs on our Pipevine plant in April 2026, which is very exciting! Because the caterpillars eat Pipevine, they store a poison that makes them and the adult butterflies taste terrible to birds, protecting them. We must never spray any pesticides on the Pipevine or nearby plants during butterfly season.",
				"secondary": "Battus philenor (Pipevine Swallowtail) is a Batesian-Müllerian chemical defence complex species with deep host-plant specialisation. Females are obligately ovipositing on Aristolochia species (Pipevine, birthwort) — California populations primarily use Aristolochia californica (California Pipevine). Caterpillars sequester aristolochic acids from their host plant, rendering themselves and adult butterflies chemically unpalatable (aposematic). Adults exhibit iridescent blue hindwing colouration that serves as a warning signal reinforced by multiple unrelated species mimicking the pattern (Battus mimicry complex including Papilio troilus and Limenitis arthemis). Eggs confirmed in the garden in April 2026 on Aristolochia californica — this is a keystone ecological record. CRITICAL management constraint: zero pesticide application to Aristolochia or adjacent vegetation while eggs, larvae, or adults are present.",
				"university": "Battus philenor (Linnaeus, 1771) — Lepidoptera: Papilionidae: Troidini. Confirmed breeding in the garden, April 2026 — eggs observed on Aristolochia californica (California Pipevine). Ecological status: KEYSTONE SPECIES for California riparian and garden ecosystems. Host specificity: larval feeding restricted to Aristolochia spp. (Aristolochiaceae); females use volatile semiochemical (aristolochic acid derivatives) for host-plant selection. Chemical sequestration: aristolochic acids (particularly aristolochic acid I and II) are accumulated in larval and adult tissues; bitter taste and probable mutagenicity in avian digestive systems create aversive conditioning in bird predators. Mimicry complex: the Pipevine Swallowtail aposematic pattern is replicated by multiple palatable Papilionidae and Nymphalidae (Müllerian and Batesian mimics), amplifying predator avoidance learning. Conservation management: Aristolochia californica must be maintained as a permanent garden element without any pesticide application; the plant is the non-negotiable prerequisite for breeding presence. Nick's Italian Pear heirloom conservation ethic extends to this species — both are irreplaceable garden genetic heritage."
			},
			"known": true,
			"focusable": true,
			"url": "/app/insects/battus-philenor",
			"photo": "019b2a00-0003-7000-8000-000000000003"
		},
		{
			"id": "chemistry/aristolochic-acid-i",
			"kind": "compound",
			"kindLabel": "Compound",
			"label": "Aristolochic Acid I",
			"scientificName": "C17H11NO7",
			"description": null,
			"known": true,
			"focusable": true,
			"url": "/chemistry/aristolochic-acid-i",
			"photo": null
		},
		{
			"id": "chemistry/aristolochic-acid-ii",
			"kind": "compound",
			"kindLabel": "Compound",
			"label": "Aristolochic Acid II",
			"scientificName": "C16H9NO6",
			"description": null,
			"known": true,
			"focusable": true,
			"url": "/chemistry/aristolochic-acid-ii",
			"photo": null
		},
		{
			"id": "plants/pipevine-larval-monitoring",
			"kind": "garden-program",
			"kindLabel": "Garden program",
			"label": "Pipevine larval monitoring",
			"scientificName": null,
			"description": {
				"preschool": "Every week we look under the leaves for tiny orange dots and dark fuzzy caterpillars.",
				"elementary": "Once a week we check the Pipevine for butterfly eggs and caterpillars so we know if any garden work nearby has to wait.",
				"secondary": "Weekly inspection cadence on the Aristolochia californica trellis from March onward, recording presence and stage of Pipevine Swallowtail eggs and larvae. The inspection log gates pesticide decisions on neighboring plantings.",
				"university": "Phenological monitoring program coupled to the pesticide-exclusion constraint. Weekly walk-bys record egg cluster counts (rust-orange spheres on leaf undersides), larval instar (dark integument with orange tubercles), and pupation events. The presence record is the gating signal for any chemical intervention within drift range."
			},
			"known": true,
			"focusable": true,
			"url": "/plants/programs/pipevine-larval-monitoring",
			"photo": null
		},
		{
			"id": "plants/pipevine-pesticide-exclusion",
			"kind": "garden-program",
			"kindLabel": "Garden program",
			"label": "Pipevine pesticide exclusion",
			"scientificName": null,
			"description": {
				"preschool": "Big special caterpillars live on this vine. We never spray near it so the caterpillars stay safe.",
				"elementary": "California Pipevine is the only food the Pipevine Swallowtail caterpillars eat. If anything that kills bugs gets on this plant, the caterpillars die and we lose our butterflies.",
				"secondary": "An absolute pesticide-exclusion zone around our Aristolochia californica trellis. Pipevine Swallowtail (Battus philenor hirsuta) larvae sequester aristolochic acids from the host foliage; any insecticide — including organic options like Bt, spinosad, pyrethrin, or insecticidal soap — eliminates the breeding cohort.",
				"university": "Constraint-bearing program protecting the sole obligate larval host of Battus philenor hirsuta on site. The exclusion is non-negotiable and overrides all integrated pest management routines for adjacent plantings while larvae or eggs are present (typically March through October at our latitude)."
			},
			"known": true,
			"focusable": true,
			"url": "/plants/programs/pipevine-pesticide-exclusion",
			"photo": null
		}
	],
	"links": [
		{
			"from": "insects/battus-philenor",
			"to": "plants/aristolochia-californica",
			"label": "larva eats",
			"why": {
				"preschool": "The caterpillars are dark with soft red spikes. They only eat the Pipevine plant. Never spray anything on the Pipevine!",
				"elementary": "Pipevine caterpillars are dark-bodied with fleshy red filaments — bright colors that warn birds. They can only eat the California Pipevine plant, and they take the plant's natural poison into their own bodies so they become protected too. They eat a lot and grow fast.",
				"secondary": "Battus philenor larvae are aposematically colored — dark-bodied with fleshy reddish-orange filaments (scoli) — warning predators of their chemical unpalatability. They feed exclusively on Aristolochia species, sequestering aristolochic acids from host leaf tissue into their own hemolymph. Early instars feed gregariously; later instars disperse. Development proceeds through five instars over four to six weeks at Central Valley temperatures.",
				"university": "Lepidoptera: Papilionidae: Troidini. Five larval instars. Obligate monophagy on Aristolochia (most commonly A. californica in this range); host selection cued by aristolochic acid derivatives. Sequestration mechanism accumulates aristolochic acids I and II into hemolymph and integumentary tissue at concentrations producing emetic and aversive conditioning in naive avian predators. Larval warning coloration (black ground with reddish-orange fleshy tubercles) is both Müllerian signal shared with related Troidini and — at the garden's range edge — an honest individual signal, as no California mimics have evolved. Larvae can defoliate individual Aristolochia plants; host abundance is a direct population-limiting factor."
			},
			"inherited": null
		},
		{
			"from": "plants/aristolochia-californica",
			"to": "chemistry/aristolochic-acid-i",
			"label": "makes",
			"why": {
				"preschool": "The pipevine makes a special bitter chemical. It tastes terrible to most animals so they leave the leaves alone. The pipevine swallowtail caterpillar is the only one who can eat it, and it borrows the bitterness as armor.",
				"elementary": "California Pipevine produces aristolochic acid in its leaves and stems. It tastes awful and is poisonous to most animals, so they don't eat the plant. Pipevine Swallowtail caterpillars have a trick — they eat the leaves and store the chemical in their bodies, which keeps birds from eating them.",
				"secondary": "Aristolochic acid I is the principal nitrophenanthrene defensive metabolite of Aristolochia californica, present constitutively in foliage, stems, and roots. The compound is acutely toxic to most herbivores and is sequestered by Battus philenor hirsuta larvae for life-long chemical defense — the larvae and adults retain enough acid to be unpalatable to vertebrate predators.",
				"university": "Aristolochic acid I (8-methoxy-6-nitrophenanthrene-1-carboxylic acid) is the dominant alkaloid of Aristolochia californica, accumulated constitutively in vegetative tissue at concentrations sufficient to enforce host specialisation. The defensive co-evolution with Battus philenor is the textbook example of obligate sequestration in California: larvae acquire AA-I trans-cuticularly during feeding, retain it through metamorphosis, and the adult butterfly remains unpalatable to avian predators. AA-I is also a Group 1 IARC carcinogen, nephrotoxic in mammals at sub-acute doses, and is the basis of the absolute pesticide-exclusion constraint on the host trellis."
			},
			"inherited": null
		},
		{
			"from": "plants/aristolochia-californica",
			"to": "chemistry/aristolochic-acid-ii",
			"label": "makes",
			"why": {
				"preschool": "Pipevine makes a second bitter chemical too, almost the same as the first one but a little weaker.",
				"elementary": "California Pipevine also has aristolochic acid II, a close cousin of aristolochic acid I. It does the same job — keeping animals from eating the leaves — but it's a little less strong.",
				"secondary": "Aristolochic acid II is the demethoxy derivative of AA-I, present at lower concentrations in the same tissues. Slightly less bioavailable than AA-I (about a third the absorption rate), but contributes additively to the defensive chemistry of A. californica and is co-sequestered by Battus philenor larvae.",
				"university": "Aristolochic acid II (6-nitrophenanthrene-1-carboxylic acid) co-occurs with AA-I in Aristolochia californica at roughly 30-40% the AA-I concentration. The reduced cuticular permeability — driven by the absence of the C-8 methoxy group — yields proportionally lower mammalian toxicity per unit dose, but the IARC Group 1 carcinogen classification still applies. Both isomers are recovered from sequestering larvae in the Battus philenor system."
			},
			"inherited": null
		},
		{
			"from": "plants/aristolochia-californica",
			"to": "plants/pipevine-larval-monitoring",
			"label": "protected by",
			"why": {
				"preschool": "Every week we look under the leaves for tiny orange dots and dark fuzzy caterpillars.",
				"elementary": "Once a week we check the Pipevine for butterfly eggs and caterpillars so we know if any garden work nearby has to wait.",
				"secondary": "Weekly inspection cadence on the Aristolochia californica trellis from March onward, recording presence and stage of Pipevine Swallowtail eggs and larvae. The inspection log gates pesticide decisions on neighboring plantings.",
				"university": "Phenological monitoring program coupled to the pesticide-exclusion constraint. Weekly walk-bys record egg cluster counts (rust-orange spheres on leaf undersides), larval instar (dark integument with orange tubercles), and pupation events. The presence record is the gating signal for any chemical intervention within drift range."
			},
			"inherited": null
		},
		{
			"from": "plants/aristolochia-californica",
			"to": "plants/pipevine-pesticide-exclusion",
			"label": "protected by",
			"why": {
				"preschool": "Big special caterpillars live on this vine. We never spray near it so the caterpillars stay safe.",
				"elementary": "California Pipevine is the only food the Pipevine Swallowtail caterpillars eat. If anything that kills bugs gets on this plant, the caterpillars die and we lose our butterflies.",
				"secondary": "An absolute pesticide-exclusion zone around our Aristolochia californica trellis. Pipevine Swallowtail (Battus philenor hirsuta) larvae sequester aristolochic acids from the host foliage; any insecticide — including organic options like Bt, spinosad, pyrethrin, or insecticidal soap — eliminates the breeding cohort.",
				"university": "Constraint-bearing program protecting the sole obligate larval host of Battus philenor hirsuta on site. The exclusion is non-negotiable and overrides all integrated pest management routines for adjacent plantings while larvae or eggs are present (typically March through October at our latitude)."
			},
			"inherited": null
		},
		{
			"from": "insects/battus-philenor",
			"to": "chemistry/aristolochic-acid-i",
			"label": "stores as armour",
			"why": {
				"preschool": "The butterfly lays shiny red eggs in little bunches on the Pipevine plant. The red color warns animals not to eat them. The caterpillars are dark with soft red spikes. They only eat the Pipevine plant. Never spray anything on the Pipevine! The caterpillar hangs upside-down and turns into a chrysalis. Some wait just a little, some wait all winter, before becoming butterflies. The butterfly is big and dark and shiny blue-green. It drinks from flowers and visits the Pipevine plant to lay eggs.",
				"elementary": "Female Pipevine Swallowtails lay bright brick-red egg clusters on the young tips of California Pipevine. The mother passes her plant-based poison into the eggs, so even before hatching they are protected. The red color tells birds and lizards to leave them alone. Pipevine caterpillars are dark-bodied with fleshy red filaments — bright colors that warn birds. They can only eat the California Pipevine plant, and they take the plant's natural poison into their own bodies so they become protected too. They eat a lot and grow fast. When a Pipevine caterpillar is done eating, it finds a stem, spins a silk belt, and becomes a chrysalis. Some chrysalises hatch into butterflies a few weeks later; others wait through the whole winter and hatch the next spring. In one batch of siblings you get both kinds — it depends on the water in the leaves they ate. Pipevine Swallowtail adults are beautiful dark butterflies with iridescent blue and green hindwings. The shining colors are a warning to birds that they taste terrible. Adults drink nectar from many flowers and the females lay eggs on the California Pipevine. They fly from late winter all the way through autumn.",
				"secondary": "Battus philenor females oviposit clusters of 5–20 bright brick-red eggs exclusively on young tender shoots of Aristolochia species (Aristolochiaceae). Maternal provisioning transfers sequestered aristolochic acids into the egg chorion, producing a chemically defended propagule stage. The conspicuous red coloration is aposematic — advertising unpalatability before the larva has acquired its own toxin load. Battus philenor larvae are aposematically colored — dark-bodied with fleshy reddish-orange filaments (scoli) — warning predators of their chemical unpalatability. They feed exclusively on Aristolochia species, sequestering aristolochic acids from host leaf tissue into their own hemolymph. Early instars feed gregariously; later instars disperse. Development proceeds through five instars over four to six weeks at Central Valley temperatures. Battus philenor pupae attach to stems by cremaster and silk girdle. The chrysalis is dimorphic — either green or brown with delicate golden filigree — and is the only cryptic stage in an otherwise aposematic life cycle. Split diapause produces both direct-developers (eclose within weeks) and diapausers (overwinter and eclose in spring) from a single clutch, regulated by larval food water content rather than photoperiod. This is the mechanism behind the species's indeterminate voltinism. Battus philenor adults are large dark swallowtails with iridescent blue to blue-green hindwing scaling, forming the aposematic signal of the species's chemical defense. They are the model species in a mimicry complex that includes Papilio troilus (Spicebush Swallowtail), female Papilio polyxenes (Black Swallowtail), Limenitis arthemis astyanax (Red-spotted Purple), and dark-morph female Papilio glaucus — though in California the species occurs without local mimics. Adults nectar widely; females return to Aristolochia californica for oviposition.",
				"university": "Oviposition is obligate on Aristolochia spp. (Aristolochiaceae); in the garden on A. californica confirmed April 2026. Clutch size typically 5–20 per oviposition bout, deposited on young, chemically richest shoot tips. The brick-red chorion carries maternally transferred aristolochic acid derivatives, producing an aposematic chemically defended egg stage. Host selection is mediated by volatile aristolochic acid derivatives acting as ovipositional stimulants; this semiochemical dependence is why host-switching is evolutionarily constrained. Lepidoptera: Papilionidae: Troidini. Five larval instars. Obligate monophagy on Aristolochia (most commonly A. californica in this range); host selection cued by aristolochic acid derivatives. Sequestration mechanism accumulates aristolochic acids I and II into hemolymph and integumentary tissue at concentrations producing emetic and aversive conditioning in naive avian predators. Larval warning coloration (black ground with reddish-orange fleshy tubercles) is both Müllerian signal shared with related Troidini and — at the garden's range edge — an honest individual signal, as no California mimics have evolved. Larvae can defoliate individual Aristolochia plants; host abundance is a direct population-limiting factor. Pupation by cremaster-and-girdle attachment to woody substrate; prepupal larvae leave the host plant and move several metres to pupate. Chrysalis dimorphism (green / brown with golden filigree) is the sole cryptic stage in the life cycle — chemical defense is retained but aposematic signaling is suspended. Diapause regulation is decoupled from photoperiod and cued by larval food water content at pupation; this mechanism generates the mixed direct-developer / diapauser cohort from a single clutch and explains site-level INDETERMINATE voltinism. Retention of aristolochic acids through metamorphosis is a non-trivial biochemical trait — the compounds survive the reorganization that destroys many other sequestered secondary metabolites in Lepidoptera. Adult wingspan 70–100 mm; marked sexual dimorphism with males showing more extensive iridescent blue hindwing coloration. Adults are strong fliers and range widely along riparian corridors. Aristolochic acid expression in wing scales, hemolymph, and integumentary tissues — predator naive-conditioning trials demonstrate strong aversive learning on first encounter. Mimicry complex: California populations present the model phenotype without local mimics, consistent with molecular evidence of recent (late Quaternary) colonization. Adult lifespan typically 2–4 weeks; overwintering-emerged spring brood can live longer given cooler thermal regime. Nectar reliance is broad but Yellow Star Thistle bridges the mid-summer floral gap in the garden."
			},
			"inherited": null
		},
		{
			"from": "insects/battus-philenor",
			"to": "chemistry/aristolochic-acid-ii",
			"label": "stores as armour",
			"why": {
				"preschool": "The butterfly lays shiny red eggs in little bunches on the Pipevine plant. The red color warns animals not to eat them. The caterpillars are dark with soft red spikes. They only eat the Pipevine plant. Never spray anything on the Pipevine! The caterpillar hangs upside-down and turns into a chrysalis. Some wait just a little, some wait all winter, before becoming butterflies. The butterfly is big and dark and shiny blue-green. It drinks from flowers and visits the Pipevine plant to lay eggs.",
				"elementary": "Female Pipevine Swallowtails lay bright brick-red egg clusters on the young tips of California Pipevine. The mother passes her plant-based poison into the eggs, so even before hatching they are protected. The red color tells birds and lizards to leave them alone. Pipevine caterpillars are dark-bodied with fleshy red filaments — bright colors that warn birds. They can only eat the California Pipevine plant, and they take the plant's natural poison into their own bodies so they become protected too. They eat a lot and grow fast. When a Pipevine caterpillar is done eating, it finds a stem, spins a silk belt, and becomes a chrysalis. Some chrysalises hatch into butterflies a few weeks later; others wait through the whole winter and hatch the next spring. In one batch of siblings you get both kinds — it depends on the water in the leaves they ate. Pipevine Swallowtail adults are beautiful dark butterflies with iridescent blue and green hindwings. The shining colors are a warning to birds that they taste terrible. Adults drink nectar from many flowers and the females lay eggs on the California Pipevine. They fly from late winter all the way through autumn.",
				"secondary": "Battus philenor females oviposit clusters of 5–20 bright brick-red eggs exclusively on young tender shoots of Aristolochia species (Aristolochiaceae). Maternal provisioning transfers sequestered aristolochic acids into the egg chorion, producing a chemically defended propagule stage. The conspicuous red coloration is aposematic — advertising unpalatability before the larva has acquired its own toxin load. Battus philenor larvae are aposematically colored — dark-bodied with fleshy reddish-orange filaments (scoli) — warning predators of their chemical unpalatability. They feed exclusively on Aristolochia species, sequestering aristolochic acids from host leaf tissue into their own hemolymph. Early instars feed gregariously; later instars disperse. Development proceeds through five instars over four to six weeks at Central Valley temperatures. Battus philenor pupae attach to stems by cremaster and silk girdle. The chrysalis is dimorphic — either green or brown with delicate golden filigree — and is the only cryptic stage in an otherwise aposematic life cycle. Split diapause produces both direct-developers (eclose within weeks) and diapausers (overwinter and eclose in spring) from a single clutch, regulated by larval food water content rather than photoperiod. This is the mechanism behind the species's indeterminate voltinism. Battus philenor adults are large dark swallowtails with iridescent blue to blue-green hindwing scaling, forming the aposematic signal of the species's chemical defense. They are the model species in a mimicry complex that includes Papilio troilus (Spicebush Swallowtail), female Papilio polyxenes (Black Swallowtail), Limenitis arthemis astyanax (Red-spotted Purple), and dark-morph female Papilio glaucus — though in California the species occurs without local mimics. Adults nectar widely; females return to Aristolochia californica for oviposition.",
				"university": "Oviposition is obligate on Aristolochia spp. (Aristolochiaceae); in the garden on A. californica confirmed April 2026. Clutch size typically 5–20 per oviposition bout, deposited on young, chemically richest shoot tips. The brick-red chorion carries maternally transferred aristolochic acid derivatives, producing an aposematic chemically defended egg stage. Host selection is mediated by volatile aristolochic acid derivatives acting as ovipositional stimulants; this semiochemical dependence is why host-switching is evolutionarily constrained. Lepidoptera: Papilionidae: Troidini. Five larval instars. Obligate monophagy on Aristolochia (most commonly A. californica in this range); host selection cued by aristolochic acid derivatives. Sequestration mechanism accumulates aristolochic acids I and II into hemolymph and integumentary tissue at concentrations producing emetic and aversive conditioning in naive avian predators. Larval warning coloration (black ground with reddish-orange fleshy tubercles) is both Müllerian signal shared with related Troidini and — at the garden's range edge — an honest individual signal, as no California mimics have evolved. Larvae can defoliate individual Aristolochia plants; host abundance is a direct population-limiting factor. Pupation by cremaster-and-girdle attachment to woody substrate; prepupal larvae leave the host plant and move several metres to pupate. Chrysalis dimorphism (green / brown with golden filigree) is the sole cryptic stage in the life cycle — chemical defense is retained but aposematic signaling is suspended. Diapause regulation is decoupled from photoperiod and cued by larval food water content at pupation; this mechanism generates the mixed direct-developer / diapauser cohort from a single clutch and explains site-level INDETERMINATE voltinism. Retention of aristolochic acids through metamorphosis is a non-trivial biochemical trait — the compounds survive the reorganization that destroys many other sequestered secondary metabolites in Lepidoptera. Adult wingspan 70–100 mm; marked sexual dimorphism with males showing more extensive iridescent blue hindwing coloration. Adults are strong fliers and range widely along riparian corridors. Aristolochic acid expression in wing scales, hemolymph, and integumentary tissues — predator naive-conditioning trials demonstrate strong aversive learning on first encounter. Mimicry complex: California populations present the model phenotype without local mimics, consistent with molecular evidence of recent (late Quaternary) colonization. Adult lifespan typically 2–4 weeks; overwintering-emerged spring brood can live longer given cooler thermal regime. Nectar reliance is broad but Yellow Star Thistle bridges the mid-summer floral gap in the garden."
			},
			"inherited": null
		}
	]
} satisfies RelationshipView;
