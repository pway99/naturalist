import type { InsectSpeciesView } from '../index';

/**
 * A real answer of `GET /api/v1/insects/species/battus-philenor` to an anonymous viewer, recorded once from the
 * insects test context. `satisfies` makes a schema change that breaks it fail `npm run check`.
 */
export const battus = {
	"id": "insects/battus-philenor",
	"trees": {
		"lineage": [
			{
				"label": "Eukaryota",
				"rank": null,
				"clade": "eukaryota",
				"eolPage": "2908256"
			},
			{
				"label": "Opisthokonta",
				"rank": null,
				"clade": null,
				"eolPage": "2910700"
			},
			{
				"label": "Animalia",
				"rank": "Kingdom",
				"clade": "animalia",
				"eolPage": "1"
			},
			{
				"label": "Bilateria",
				"rank": null,
				"clade": null,
				"eolPage": "3014411"
			},
			{
				"label": "Protostomia",
				"rank": null,
				"clade": null,
				"eolPage": "10459935"
			},
			{
				"label": "Ecdysozoa",
				"rank": null,
				"clade": null,
				"eolPage": "8880788"
			},
			{
				"label": "Arthropoda",
				"rank": "Phylum",
				"clade": "arthropoda",
				"eolPage": "164"
			},
			{
				"label": "Pancrustacea",
				"rank": null,
				"clade": null,
				"eolPage": "10578120"
			},
			{
				"label": "Hexapoda",
				"rank": null,
				"clade": null,
				"eolPage": "2634370"
			},
			{
				"label": "Insecta",
				"rank": "Class",
				"clade": "insecta",
				"eolPage": "344"
			},
			{
				"label": "Pterygota",
				"rank": null,
				"clade": null,
				"eolPage": "2634372"
			},
			{
				"label": "Neoptera",
				"rank": null,
				"clade": null,
				"eolPage": "1327472"
			},
			{
				"label": "Holometabola",
				"rank": null,
				"clade": "holometabola",
				"eolPage": "3016961"
			},
			{
				"label": "Amphiesmenoptera",
				"rank": null,
				"clade": null,
				"eolPage": "10588138"
			},
			{
				"label": "Lepidoptera",
				"rank": "Order",
				"clade": "lepidoptera",
				"eolPage": "747"
			},
			{
				"label": "Glossata",
				"rank": null,
				"clade": null,
				"eolPage": "10591871"
			},
			{
				"label": "Coelolepida",
				"rank": null,
				"clade": null,
				"eolPage": "42386804"
			},
			{
				"label": "Myoglossata",
				"rank": null,
				"clade": null,
				"eolPage": "12087032"
			},
			{
				"label": "Neolepidoptera",
				"rank": null,
				"clade": null,
				"eolPage": "7027213"
			},
			{
				"label": "Heteroneura",
				"rank": null,
				"clade": null,
				"eolPage": "1331575"
			},
			{
				"label": "Eulepidoptera",
				"rank": null,
				"clade": null,
				"eolPage": "42386808"
			},
			{
				"label": "Ditrysia",
				"rank": null,
				"clade": null,
				"eolPage": "3017645"
			},
			{
				"label": "Apoditrysia",
				"rank": null,
				"clade": null,
				"eolPage": "11554376"
			},
			{
				"label": "Obtectomera",
				"rank": null,
				"clade": null,
				"eolPage": "11564941"
			},
			{
				"label": "Papilionoidea",
				"rank": null,
				"clade": "papilionoidea",
				"eolPage": "854"
			},
			{
				"label": "Papilionidae",
				"rank": "Family",
				"clade": "papilionidae",
				"eolPage": "884"
			}
		],
		"clades": [
			{
				"label": "Eukaryota",
				"clade": "eukaryota",
				"betweenRungs": false,
				"narrower": [
					{
						"label": "Animalia",
						"rank": "Kingdom",
						"clade": "animalia",
						"eolPage": "1"
					},
					{
						"label": "Plantae",
						"rank": "Kingdom",
						"clade": "plantae",
						"eolPage": "42430800"
					}
				]
			},
			{
				"label": "Animalia",
				"clade": "animalia",
				"betweenRungs": false,
				"narrower": [
					{
						"label": "Arthropoda",
						"rank": "Phylum",
						"clade": "arthropoda",
						"eolPage": "164"
					}
				]
			},
			{
				"label": "Arthropoda",
				"clade": "arthropoda",
				"betweenRungs": false,
				"narrower": [
					{
						"label": "Arachnida",
						"rank": "Class",
						"clade": "arachnida",
						"eolPage": "165"
					},
					{
						"label": "Insecta",
						"rank": "Class",
						"clade": "insecta",
						"eolPage": "344"
					}
				]
			},
			{
				"label": "Insecta",
				"clade": "insecta",
				"betweenRungs": false,
				"narrower": [
					{
						"label": "Blattodea",
						"rank": "Order",
						"clade": "blattodea",
						"eolPage": "413"
					},
					{
						"label": "Hemiptera",
						"rank": "Order",
						"clade": "hemiptera",
						"eolPage": "539"
					},
					{
						"label": "Holometabola",
						"rank": null,
						"clade": "holometabola",
						"eolPage": "3016961"
					}
				]
			},
			{
				"label": "Holometabola",
				"clade": "holometabola",
				"betweenRungs": false,
				"narrower": [
					{
						"label": "Apoidea",
						"rank": null,
						"clade": "apoidea",
						"eolPage": "676"
					},
					{
						"label": "Drosophilinae",
						"rank": null,
						"clade": "drosophilinae",
						"eolPage": null
					},
					{
						"label": "Lepidoptera",
						"rank": "Order",
						"clade": "lepidoptera",
						"eolPage": "747"
					}
				]
			},
			{
				"label": "Lepidoptera",
				"clade": "lepidoptera",
				"betweenRungs": false,
				"narrower": [
					{
						"label": "Papilionoidea",
						"rank": null,
						"clade": "papilionoidea",
						"eolPage": "854"
					}
				]
			},
			{
				"label": "Papilionoidea",
				"clade": "papilionoidea",
				"betweenRungs": false,
				"narrower": [
					{
						"label": "Papilionidae",
						"rank": "Family",
						"clade": "papilionidae",
						"eolPage": "884"
					}
				]
			},
			{
				"label": "Papilionidae",
				"clade": "papilionidae",
				"betweenRungs": false,
				"narrower": [
					{
						"label": "Troidini",
						"rank": null,
						"clade": "troidini",
						"eolPage": null
					}
				]
			},
			{
				"label": "Troidini",
				"clade": "troidini",
				"betweenRungs": true,
				"narrower": []
			}
		],
		"ranks": [
			{
				"rank": "Kingdom",
				"label": "Animalia",
				"clade": "animalia",
				"slug": null,
				"catalogueRoot": false,
				"genusOrBelow": false,
				"peers": [
					{
						"label": "Plantae",
						"catalogue": "plantae"
					}
				]
			},
			{
				"rank": "Phylum",
				"label": "Arthropoda",
				"clade": "arthropoda",
				"slug": null,
				"catalogueRoot": false,
				"genusOrBelow": false,
				"peers": []
			},
			{
				"rank": "Class",
				"label": "Insecta",
				"clade": "insecta",
				"slug": null,
				"catalogueRoot": true,
				"genusOrBelow": false,
				"peers": [
					{
						"label": "Arachnida",
						"catalogue": "arachnida"
					}
				]
			},
			{
				"rank": "Order",
				"label": "Lepidoptera",
				"clade": null,
				"slug": "lepidoptera",
				"catalogueRoot": false,
				"genusOrBelow": false,
				"peers": []
			},
			{
				"rank": "Family",
				"label": "Papilionidae",
				"clade": null,
				"slug": "papilionidae",
				"catalogueRoot": false,
				"genusOrBelow": false,
				"peers": []
			},
			{
				"rank": "Genus",
				"label": "Battus",
				"clade": null,
				"slug": "battus",
				"catalogueRoot": false,
				"genusOrBelow": true,
				"peers": []
			},
			{
				"rank": "Species",
				"label": "Battus philenor",
				"clade": null,
				"slug": "battus-philenor",
				"catalogueRoot": false,
				"genusOrBelow": true,
				"peers": []
			}
		],
		"gap": null
	},
	"commonName": "Pipevine Swallowtail",
	"scientificName": "Battus philenor",
	"kindLabel": "Insect",
	"guilds": [
		"Keystone"
	],
	"beneficial": true,
	"description": {
		"preschool": "The Pipevine Swallowtail is a beautiful dark butterfly with blue and green shining wings. Its caterpillars only eat one special plant — the California Pipevine. We found their eggs on our Pipevine plant in April! We must never spray anything on the Pipevine because it would hurt these special butterflies.",
		"elementary": "The Pipevine Swallowtail is one of the most beautiful butterflies in California. It has dark wings that shine blue and green in the light. The caterpillars can only survive by eating California Pipevine leaves — no other plant will do. We found Pipevine Swallowtail eggs on our Pipevine plant in April 2026, which is very exciting! Because the caterpillars eat Pipevine, they store a poison that makes them and the adult butterflies taste terrible to birds, protecting them. We must never spray any pesticides on the Pipevine or nearby plants during butterfly season.",
		"secondary": "Battus philenor (Pipevine Swallowtail) is a Batesian-Müllerian chemical defence complex species with deep host-plant specialisation. Females are obligately ovipositing on Aristolochia species (Pipevine, birthwort) — California populations primarily use Aristolochia californica (California Pipevine). Caterpillars sequester aristolochic acids from their host plant, rendering themselves and adult butterflies chemically unpalatable (aposematic). Adults exhibit iridescent blue hindwing colouration that serves as a warning signal reinforced by multiple unrelated species mimicking the pattern (Battus mimicry complex including Papilio troilus and Limenitis arthemis). Eggs confirmed in the garden in April 2026 on Aristolochia californica — this is a keystone ecological record. CRITICAL management constraint: zero pesticide application to Aristolochia or adjacent vegetation while eggs, larvae, or adults are present.",
		"university": "Battus philenor (Linnaeus, 1771) — Lepidoptera: Papilionidae: Troidini. Confirmed breeding in the garden, April 2026 — eggs observed on Aristolochia californica (California Pipevine). Ecological status: KEYSTONE SPECIES for California riparian and garden ecosystems. Host specificity: larval feeding restricted to Aristolochia spp. (Aristolochiaceae); females use volatile semiochemical (aristolochic acid derivatives) for host-plant selection. Chemical sequestration: aristolochic acids (particularly aristolochic acid I and II) are accumulated in larval and adult tissues; bitter taste and probable mutagenicity in avian digestive systems create aversive conditioning in bird predators. Mimicry complex: the Pipevine Swallowtail aposematic pattern is replicated by multiple palatable Papilionidae and Nymphalidae (Müllerian and Batesian mimics), amplifying predator avoidance learning. Conservation management: Aristolochia californica must be maintained as a permanent garden element without any pesticide application; the plant is the non-negotiable prerequisite for breeding presence. Nick's Italian Pear heirloom conservation ethic extends to this species — both are irreplaceable garden genetic heritage."
	},
	"sightingNote": "CRITICAL — eggs confirmed on Aristolochia californica (California Pipevine) in the garden, April 2026. Never apply pesticides to Pipevine plant or within 3 meters of it during the growing season. This is an irreversible ecological commitment. Breeding confirmed.",
	"photos": [
		{
			"photo": "019b2a00-0003-7000-8000-000000000003",
			"added": "2026-05-09T23:38:37.392285Z",
			"yours": false,
			"observedOn": null
		}
	],
	"photoCount": 1,
	"stages": [
		{
			"kind": "egg",
			"label": "Egg",
			"description": {
				"preschool": "The butterfly lays shiny red eggs in little bunches on the Pipevine plant. The red color warns animals not to eat them.",
				"elementary": "Female Pipevine Swallowtails lay bright brick-red egg clusters on the young tips of California Pipevine. The mother passes her plant-based poison into the eggs, so even before hatching they are protected. The red color tells birds and lizards to leave them alone.",
				"secondary": "Battus philenor females oviposit clusters of 5–20 bright brick-red eggs exclusively on young tender shoots of Aristolochia species (Aristolochiaceae). Maternal provisioning transfers sequestered aristolochic acids into the egg chorion, producing a chemically defended propagule stage. The conspicuous red coloration is aposematic — advertising unpalatability before the larva has acquired its own toxin load.",
				"university": "Oviposition is obligate on Aristolochia spp. (Aristolochiaceae); in the garden on A. californica confirmed April 2026. Clutch size typically 5–20 per oviposition bout, deposited on young, chemically richest shoot tips. The brick-red chorion carries maternally transferred aristolochic acid derivatives, producing an aposematic chemically defended egg stage. Host selection is mediated by volatile aristolochic acid derivatives acting as ovipositional stimulants; this semiochemical dependence is why host-switching is evolutionarily constrained."
			},
			"defence": {
				"role": "Maternal transfer",
				"note": "Brick-red egg coloration advertises maternal deposition of aristolochic acids into the chorion. Defended before hatching.",
				"compounds": [
					{
						"id": "chemistry/aristolochic-acid-i",
						"label": "Aristolochic acid i"
					},
					{
						"id": "chemistry/aristolochic-acid-ii",
						"label": "Aristolochic acid ii"
					}
				]
			}
		},
		{
			"kind": "larva",
			"label": "Larva",
			"description": {
				"preschool": "The caterpillars are dark with soft red spikes. They only eat the Pipevine plant. Never spray anything on the Pipevine!",
				"elementary": "Pipevine caterpillars are dark-bodied with fleshy red filaments — bright colors that warn birds. They can only eat the California Pipevine plant, and they take the plant's natural poison into their own bodies so they become protected too. They eat a lot and grow fast.",
				"secondary": "Battus philenor larvae are aposematically colored — dark-bodied with fleshy reddish-orange filaments (scoli) — warning predators of their chemical unpalatability. They feed exclusively on Aristolochia species, sequestering aristolochic acids from host leaf tissue into their own hemolymph. Early instars feed gregariously; later instars disperse. Development proceeds through five instars over four to six weeks at Central Valley temperatures.",
				"university": "Lepidoptera: Papilionidae: Troidini. Five larval instars. Obligate monophagy on Aristolochia (most commonly A. californica in this range); host selection cued by aristolochic acid derivatives. Sequestration mechanism accumulates aristolochic acids I and II into hemolymph and integumentary tissue at concentrations producing emetic and aversive conditioning in naive avian predators. Larval warning coloration (black ground with reddish-orange fleshy tubercles) is both Müllerian signal shared with related Troidini and — at the garden's range edge — an honest individual signal, as no California mimics have evolved. Larvae can defoliate individual Aristolochia plants; host abundance is a direct population-limiting factor."
			},
			"defence": {
				"role": "Acquisition",
				"note": "Primary sequestration site. Larvae accumulate aristolochic acids I and II from Aristolochia californica leaf tissue into their own hemolymph and body tissues; this acquired toxin load is retained through pupation and adulthood.",
				"compounds": [
					{
						"id": "chemistry/aristolochic-acid-i",
						"label": "Aristolochic acid i"
					},
					{
						"id": "chemistry/aristolochic-acid-ii",
						"label": "Aristolochic acid ii"
					}
				]
			}
		},
		{
			"kind": "pupa",
			"label": "Pupa",
			"description": {
				"preschool": "The caterpillar hangs upside-down and turns into a chrysalis. Some wait just a little, some wait all winter, before becoming butterflies.",
				"elementary": "When a Pipevine caterpillar is done eating, it finds a stem, spins a silk belt, and becomes a chrysalis. Some chrysalises hatch into butterflies a few weeks later; others wait through the whole winter and hatch the next spring. In one batch of siblings you get both kinds — it depends on the water in the leaves they ate.",
				"secondary": "Battus philenor pupae attach to stems by cremaster and silk girdle. The chrysalis is dimorphic — either green or brown with delicate golden filigree — and is the only cryptic stage in an otherwise aposematic life cycle. Split diapause produces both direct-developers (eclose within weeks) and diapausers (overwinter and eclose in spring) from a single clutch, regulated by larval food water content rather than photoperiod. This is the mechanism behind the species's indeterminate voltinism.",
				"university": "Pupation by cremaster-and-girdle attachment to woody substrate; prepupal larvae leave the host plant and move several metres to pupate. Chrysalis dimorphism (green / brown with golden filigree) is the sole cryptic stage in the life cycle — chemical defense is retained but aposematic signaling is suspended. Diapause regulation is decoupled from photoperiod and cued by larval food water content at pupation; this mechanism generates the mixed direct-developer / diapauser cohort from a single clutch and explains site-level INDETERMINATE voltinism. Retention of aristolochic acids through metamorphosis is a non-trivial biochemical trait — the compounds survive the reorganization that destroys many other sequestered secondary metabolites in Lepidoptera."
			},
			"defence": {
				"role": "Retention",
				"note": "Aristolochic acids acquired at larval stage are retained through the molecular reorganization of metamorphosis — biochemically non-trivial, as many sequestered compounds do not survive pupation in other lepidopterans.",
				"compounds": [
					{
						"id": "chemistry/aristolochic-acid-i",
						"label": "Aristolochic acid i"
					},
					{
						"id": "chemistry/aristolochic-acid-ii",
						"label": "Aristolochic acid ii"
					}
				]
			}
		},
		{
			"kind": "adult",
			"label": "Adult",
			"description": {
				"preschool": "The butterfly is big and dark and shiny blue-green. It drinks from flowers and visits the Pipevine plant to lay eggs.",
				"elementary": "Pipevine Swallowtail adults are beautiful dark butterflies with iridescent blue and green hindwings. The shining colors are a warning to birds that they taste terrible. Adults drink nectar from many flowers and the females lay eggs on the California Pipevine. They fly from late winter all the way through autumn.",
				"secondary": "Battus philenor adults are large dark swallowtails with iridescent blue to blue-green hindwing scaling, forming the aposematic signal of the species's chemical defense. They are the model species in a mimicry complex that includes Papilio troilus (Spicebush Swallowtail), female Papilio polyxenes (Black Swallowtail), Limenitis arthemis astyanax (Red-spotted Purple), and dark-morph female Papilio glaucus — though in California the species occurs without local mimics. Adults nectar widely; females return to Aristolochia californica for oviposition.",
				"university": "Adult wingspan 70–100 mm; marked sexual dimorphism with males showing more extensive iridescent blue hindwing coloration. Adults are strong fliers and range widely along riparian corridors. Aristolochic acid expression in wing scales, hemolymph, and integumentary tissues — predator naive-conditioning trials demonstrate strong aversive learning on first encounter. Mimicry complex: California populations present the model phenotype without local mimics, consistent with molecular evidence of recent (late Quaternary) colonization. Adult lifespan typically 2–4 weeks; overwintering-emerged spring brood can live longer given cooler thermal regime. Nectar reliance is broad but Yellow Star Thistle bridges the mid-summer floral gap in the garden."
			},
			"defence": {
				"role": "Expression",
				"note": "Adults retain and express aristolochic acids in wing scales and hemolymph. Iridescent blue hindwing coloration is the aposematic signal presented to predators; reinforced by the Battus mimicry complex across the species range (though no California mimics exist).",
				"compounds": [
					{
						"id": "chemistry/aristolochic-acid-i",
						"label": "Aristolochic acid i"
					},
					{
						"id": "chemistry/aristolochic-acid-ii",
						"label": "Aristolochic acid ii"
					}
				]
			}
		}
	],
	"defence": {
		"mechanism": "Sequestration of aristolochic acids from the larval host plant (Aristolochia californica). Toxins are retained through pupation, carried by adults, and transferred maternally to the eggs — every stage of the life cycle is chemically defended.",
		"sourceCompounds": "Aristolochic acids, principally aristolochic acid I and II, derived from Aristolochia californica (Aristolochiaceae).",
		"warningSignal": "Iridescent blue hindwing coloration in adults; conspicuous brick-red egg clusters; warningly coloured dark larvae with reddish filaments. The pupa is the exception — cryptic rather than aposematic."
	},
	"nectarSources": [
		{
			"id": "plants/raphanus-sativus",
			"label": "Raphanus sativus"
		},
		{
			"id": "plants/aesculus-californica",
			"label": "Aesculus californica"
		},
		{
			"id": "plants/dichelostemma-capitatum",
			"label": "Dichelostemma capitatum"
		},
		{
			"id": "plants/triteleia-laxa",
			"label": "Triteleia laxa"
		},
		{
			"id": "plants/eriodictyon-californicum",
			"label": "Eriodictyon californicum"
		},
		{
			"id": "plants/centaurea-solstitialis",
			"label": "Centaurea solstitialis"
		}
	],
	"fieldMarks": [
		{
			"rank": "Order",
			"label": "Lepidoptera",
			"marks": [
				"complete metamorphosis",
				"scaled wings"
			]
		}
	],
	"broods": {
		"pattern": "Indeterminate",
		"notes": "Every female's offspring include both direct-developers and diapausers, and some diapausing pupae eclose later the same year rather than overwintering. Site-level voltinism cannot be reduced to a single integer — at any given site it may be two, three, four broods, or all of these overlapping at once. Uniquely among local swallowtails, the species is unresponsive to day length; pupal dormancy appears regulated by the water content of the larval food."
	},
	"viewer": {
		"signedIn": false,
		"collected": null
	}
} satisfies InsectSpeciesView;
