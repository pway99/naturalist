import type { RelationshipView } from '../index';

/**
 * A real answer of `GET /api/v1/graph?focus=insects/vanessa-cardui`, recorded once from the running app.
 * `satisfies` makes a schema change that breaks it fail `npm run check`.
 */
export const vanessaWeb = {
	"focus": "insects/vanessa-cardui",
	"nodes": [
		{
			"id": "insects/vanessa-cardui",
			"kind": "insect",
			"kindLabel": "Insect",
			"label": "Painted Lady",
			"scientificName": "Vanessa cardui",
			"description": {
				"preschool": "The Painted Lady butterfly has orange, black, and white wings with beautiful patterns. Every year it travels a very long way — farther than any other butterfly in the world. When it visits our garden flowers, it helps pollinate them.",
				"elementary": "The Painted Lady is one of the most common butterflies in the world and it makes an amazing journey every year. In California, millions of them fly north in spring and south in autumn — a migration longer than the monarch butterfly's. Adults drink nectar from flowers and carry pollen. Their caterpillars eat thistle, mallow, and some other plants but do not harm tomatoes or vegetables. Seeing a Painted Lady means the garden is part of a much larger ecological story.",
				"secondary": "Vanessa cardui is the most widely distributed butterfly in the world, found on every continent except Antarctica and Australia. In California, it undertakes a multi-generational migratory circuit: spring migration northward from the Sonoran Desert follows the Pacific Coast and Central Valley, with populations peaking in the Bay Area and Sacramento Valley in March–April. Adults are polylectic nectarivores visiting hundreds of flower species; their large body size and active foraging make them effective pollen vectors for garden Asteraceae, Boraginaceae, and Lamiaceae. Caterpillars feed on Asteraceae (especially thistles) and Malvaceae — no Solanaceae feeding recorded. The spring 2026 Painted Lady emergence was reported as an exceptional year for Central Valley populations following wet winter conditions producing abundant larval host plant growth.",
				"university": "Vanessa cardui (Linnaeus, 1758) — Lepidoptera: Nymphalidae: Nymphalinae. Cosmopolitan. At Oak Vista, documented as spring migrant foraging on Asteraceae and sage, April 2026. Migration ecology: multigenerational circuit (2–6 generations depending on year) spanning 9,000–15,000 km round-trip from overwintering grounds in sub-Saharan Africa (or, for California populations, the Sonoran Desert); migration orientation governed by a circadian-linked sun compass and polarized light detection. Population irruptions correlated with El Niño Southern Oscillation events producing wet winters that drive Cirsium (thistle) and Malva larval host plant abundance in the Mojave and Sonoran Deserts. Pollination role: adults carry viable pollen on ventral wing scales and proboscis; floral visitation rates at Oak Vista suggest meaningful contribution to Asteraceae cross-pollination during migration peaks. Conservation note: no pesticide treatment warranted — population regulated by landscape-scale processes."
			},
			"known": true,
			"focusable": true,
			"url": "/app/insects/vanessa-cardui",
			"photo": "01a27d3c-6afe-76ce-bea3-dd59c9675c19"
		},
		{
			"id": "plants/cirsium-vulgare",
			"kind": "plant",
			"kindLabel": "Plant",
			"label": "Cirsium vulgare",
			"scientificName": null,
			"description": null,
			"known": false,
			"focusable": true,
			"url": null,
			"photo": null
		},
		{
			"id": "plants/centaurea-solstitialis",
			"kind": "plant",
			"kindLabel": "Plant",
			"label": "Centaurea solstitialis",
			"scientificName": null,
			"description": null,
			"known": false,
			"focusable": true,
			"url": null,
			"photo": null
		},
		{
			"id": "plants/cosmos-bipinnatus",
			"kind": "plant",
			"kindLabel": "Plant",
			"label": "Cosmos bipinnatus",
			"scientificName": null,
			"description": null,
			"known": false,
			"focusable": true,
			"url": null,
			"photo": null
		},
		{
			"id": "plants/asclepias-speciosa",
			"kind": "plant",
			"kindLabel": "Plant",
			"label": "Asclepias speciosa",
			"scientificName": null,
			"description": null,
			"known": false,
			"focusable": true,
			"url": null,
			"photo": null
		},
		{
			"id": "plants/verbena-lilacina",
			"kind": "plant",
			"kindLabel": "Plant",
			"label": "Verbena lilacina",
			"scientificName": null,
			"description": null,
			"known": false,
			"focusable": true,
			"url": null,
			"photo": null
		},
		{
			"id": "plants/lantana-camara",
			"kind": "plant",
			"kindLabel": "Plant",
			"label": "Lantana camara",
			"scientificName": null,
			"description": null,
			"known": false,
			"focusable": true,
			"url": null,
			"photo": null
		},
		{
			"id": "plants/malva-parviflora",
			"kind": "plant",
			"kindLabel": "Plant",
			"label": "Malva parviflora",
			"scientificName": null,
			"description": null,
			"known": false,
			"focusable": true,
			"url": null,
			"photo": null
		},
		{
			"id": "plants/borago-officinalis",
			"kind": "plant",
			"kindLabel": "Plant",
			"label": "Borago officinalis",
			"scientificName": "Borago officinalis",
			"description": {
				"preschool": "Borage has the most beautiful bright blue star-shaped flowers in the garden. Bumblebees love it — you can watch them hover upside down underneath the flower to reach the nectar inside. The flowers are edible and taste a little like cucumber.",
				"elementary": "Borage is a sturdy annual covered in stiff white hairs with vivid blue star-shaped flowers that hang downward. Bumblebees are expert visitors — they cling to the reflex petals and buzz-pollinate the cone of anthers, releasing pollen that the bee collects in its scopae. Borage produces nectar continuously and in large volume relative to flower size, making it one of the highest-value pollinator plants in the garden. The blue pigmentation (delphinidin) is among the most visually striking in the Oak Vista palette. Self-seeds reliably.",
				"secondary": "Borago officinalis (Boraginaceae) is an annual native to the Mediterranean basin. Its pendulous blue flowers are structured for buzz pollination (sonication): the anthers form a tight cone around the style, and the pollen is released only when the anther wall is vibrated at the appropriate frequency by a bee's thoracic flight muscles. This makes Bombus spp. (bumblebees) the primary pollinators and limits honeybee (which does not buzz-pollinate) to secondary visitor status. Borage is among the highest nectar-producing annual plants by volume per flower, with nectar sugar concentrations of 30–50%. At Oak Vista it serves as a sustained nectar source from spring through autumn and self-seeds so prolifically that it functions as a reliable perennial without replanting.",
				"university": "Borago officinalis L. — Boraginaceae: Boraginoideae. Flowers pentamerous, actinomorphic, with a reflex corolla exposing the stylar column and anther cone. Floral pigment: delphinidin glycosides producing the characteristic intense blue (one of the few true blues in the angiosperm palette). Sonication (buzz pollination) releases pollen from poricidal anthers — requires substrate vibration at frequencies matching Bombus flight muscle resonance (~400 Hz); Apis mellifera lacks this behaviour. Nectar production is high and continuous: measured at 0.2–0.8 mg sugar per flower per day across the bloom period. Self-seeding phenology at Oak Vista: primary seed set June–August; volunteer seedling emergence September–November for winter rosette establishment and spring bloom. The self-seeding strategy makes it ecologically perennial in practice despite being biologically annual."
			},
			"known": true,
			"focusable": true,
			"url": "/plants/borago-officinalis",
			"photo": null
		},
		{
			"id": "plants/urtica-dioica",
			"kind": "plant",
			"kindLabel": "Plant",
			"label": "Urtica dioica",
			"scientificName": null,
			"description": null,
			"known": false,
			"focusable": true,
			"url": null,
			"photo": null
		}
	],
	"links": [
		{
			"from": "insects/vanessa-cardui",
			"to": "plants/cirsium-vulgare",
			"label": "adult drinks nectar",
			"why": {
				"preschool": "Orange butterflies with white spots and dark tips fly fast through the garden. They come from very far away.",
				"elementary": "Painted ladies are orange, black, and white butterflies about the size of a monarch. They are world travelers — some individuals fly thousands of kilometers. The ones at Oak Vista in spring came from Mexico and the desert southwest. They drink nectar from many flowers and often gather at wet soil to drink minerals.",
				"secondary": "Vanessa cardui adults are medium-sized (5–9 cm wingspan) orange-and-black nymphalids with white forewing-tip markings. They are among the most cosmopolitan butterflies globally, with established populations or migratory circuits on every continent except Antarctica. Adults are broad nectar generalists and frequent mud-puddlers for mineral uptake.",
				"university": "Vanessa cardui biogeography is exceptional — possibly the most cosmopolitan butterfly species. Continuous-generation migratory populations across the Americas, Afro-Eurasian circuit, and eastern-Asian circuit, with substantial interannual variation in migration intensity. The 2019 North American painted-lady super-migration was visible from weather radar across the southwestern United States. Oak Vista populations are migratory arrivals breeding in-place across multiple summer generations before (in most years) the migratory return southward — though the return migration is less documented than the northward spring movement."
			},
			"inherited": null
		},
		{
			"from": "insects/vanessa-cardui",
			"to": "plants/centaurea-solstitialis",
			"label": "adult drinks nectar",
			"why": {
				"preschool": "Orange butterflies with white spots and dark tips fly fast through the garden. They come from very far away.",
				"elementary": "Painted ladies are orange, black, and white butterflies about the size of a monarch. They are world travelers — some individuals fly thousands of kilometers. The ones at Oak Vista in spring came from Mexico and the desert southwest. They drink nectar from many flowers and often gather at wet soil to drink minerals.",
				"secondary": "Vanessa cardui adults are medium-sized (5–9 cm wingspan) orange-and-black nymphalids with white forewing-tip markings. They are among the most cosmopolitan butterflies globally, with established populations or migratory circuits on every continent except Antarctica. Adults are broad nectar generalists and frequent mud-puddlers for mineral uptake.",
				"university": "Vanessa cardui biogeography is exceptional — possibly the most cosmopolitan butterfly species. Continuous-generation migratory populations across the Americas, Afro-Eurasian circuit, and eastern-Asian circuit, with substantial interannual variation in migration intensity. The 2019 North American painted-lady super-migration was visible from weather radar across the southwestern United States. Oak Vista populations are migratory arrivals breeding in-place across multiple summer generations before (in most years) the migratory return southward — though the return migration is less documented than the northward spring movement."
			},
			"inherited": null
		},
		{
			"from": "insects/vanessa-cardui",
			"to": "plants/cosmos-bipinnatus",
			"label": "adult drinks nectar",
			"why": {
				"preschool": "Orange butterflies with white spots and dark tips fly fast through the garden. They come from very far away.",
				"elementary": "Painted ladies are orange, black, and white butterflies about the size of a monarch. They are world travelers — some individuals fly thousands of kilometers. The ones at Oak Vista in spring came from Mexico and the desert southwest. They drink nectar from many flowers and often gather at wet soil to drink minerals.",
				"secondary": "Vanessa cardui adults are medium-sized (5–9 cm wingspan) orange-and-black nymphalids with white forewing-tip markings. They are among the most cosmopolitan butterflies globally, with established populations or migratory circuits on every continent except Antarctica. Adults are broad nectar generalists and frequent mud-puddlers for mineral uptake.",
				"university": "Vanessa cardui biogeography is exceptional — possibly the most cosmopolitan butterfly species. Continuous-generation migratory populations across the Americas, Afro-Eurasian circuit, and eastern-Asian circuit, with substantial interannual variation in migration intensity. The 2019 North American painted-lady super-migration was visible from weather radar across the southwestern United States. Oak Vista populations are migratory arrivals breeding in-place across multiple summer generations before (in most years) the migratory return southward — though the return migration is less documented than the northward spring movement."
			},
			"inherited": null
		},
		{
			"from": "insects/vanessa-cardui",
			"to": "plants/asclepias-speciosa",
			"label": "adult drinks nectar",
			"why": {
				"preschool": "Orange butterflies with white spots and dark tips fly fast through the garden. They come from very far away.",
				"elementary": "Painted ladies are orange, black, and white butterflies about the size of a monarch. They are world travelers — some individuals fly thousands of kilometers. The ones at Oak Vista in spring came from Mexico and the desert southwest. They drink nectar from many flowers and often gather at wet soil to drink minerals.",
				"secondary": "Vanessa cardui adults are medium-sized (5–9 cm wingspan) orange-and-black nymphalids with white forewing-tip markings. They are among the most cosmopolitan butterflies globally, with established populations or migratory circuits on every continent except Antarctica. Adults are broad nectar generalists and frequent mud-puddlers for mineral uptake.",
				"university": "Vanessa cardui biogeography is exceptional — possibly the most cosmopolitan butterfly species. Continuous-generation migratory populations across the Americas, Afro-Eurasian circuit, and eastern-Asian circuit, with substantial interannual variation in migration intensity. The 2019 North American painted-lady super-migration was visible from weather radar across the southwestern United States. Oak Vista populations are migratory arrivals breeding in-place across multiple summer generations before (in most years) the migratory return southward — though the return migration is less documented than the northward spring movement."
			},
			"inherited": null
		},
		{
			"from": "insects/vanessa-cardui",
			"to": "plants/verbena-lilacina",
			"label": "adult drinks nectar",
			"why": {
				"preschool": "Orange butterflies with white spots and dark tips fly fast through the garden. They come from very far away.",
				"elementary": "Painted ladies are orange, black, and white butterflies about the size of a monarch. They are world travelers — some individuals fly thousands of kilometers. The ones at Oak Vista in spring came from Mexico and the desert southwest. They drink nectar from many flowers and often gather at wet soil to drink minerals.",
				"secondary": "Vanessa cardui adults are medium-sized (5–9 cm wingspan) orange-and-black nymphalids with white forewing-tip markings. They are among the most cosmopolitan butterflies globally, with established populations or migratory circuits on every continent except Antarctica. Adults are broad nectar generalists and frequent mud-puddlers for mineral uptake.",
				"university": "Vanessa cardui biogeography is exceptional — possibly the most cosmopolitan butterfly species. Continuous-generation migratory populations across the Americas, Afro-Eurasian circuit, and eastern-Asian circuit, with substantial interannual variation in migration intensity. The 2019 North American painted-lady super-migration was visible from weather radar across the southwestern United States. Oak Vista populations are migratory arrivals breeding in-place across multiple summer generations before (in most years) the migratory return southward — though the return migration is less documented than the northward spring movement."
			},
			"inherited": null
		},
		{
			"from": "insects/vanessa-cardui",
			"to": "plants/lantana-camara",
			"label": "adult drinks nectar",
			"why": {
				"preschool": "Orange butterflies with white spots and dark tips fly fast through the garden. They come from very far away.",
				"elementary": "Painted ladies are orange, black, and white butterflies about the size of a monarch. They are world travelers — some individuals fly thousands of kilometers. The ones at Oak Vista in spring came from Mexico and the desert southwest. They drink nectar from many flowers and often gather at wet soil to drink minerals.",
				"secondary": "Vanessa cardui adults are medium-sized (5–9 cm wingspan) orange-and-black nymphalids with white forewing-tip markings. They are among the most cosmopolitan butterflies globally, with established populations or migratory circuits on every continent except Antarctica. Adults are broad nectar generalists and frequent mud-puddlers for mineral uptake.",
				"university": "Vanessa cardui biogeography is exceptional — possibly the most cosmopolitan butterfly species. Continuous-generation migratory populations across the Americas, Afro-Eurasian circuit, and eastern-Asian circuit, with substantial interannual variation in migration intensity. The 2019 North American painted-lady super-migration was visible from weather radar across the southwestern United States. Oak Vista populations are migratory arrivals breeding in-place across multiple summer generations before (in most years) the migratory return southward — though the return migration is less documented than the northward spring movement."
			},
			"inherited": null
		},
		{
			"from": "insects/vanessa-cardui",
			"to": "plants/cirsium-vulgare",
			"label": "larva eats",
			"why": {
				"preschool": "The little spiky caterpillar lives in a messy silk tent on a thistle.",
				"elementary": "Painted lady caterpillars are spiky and dark with yellowish markings. They make loose silk-tent shelters on their host plants, feeding inside and venturing out to find new leaves. They develop quickly — from egg to pupa in less than a month in warm weather.",
				"secondary": "Vanessa cardui larvae are spine-bearing, dark, with variable yellow lateral markings; they construct loose silk-leaf shelters on the host plant and feed from within. Rapid development (2–4 weeks from hatch) supports the multiple-generation migration cycle.",
				"university": "Vanessa larval shelter-construction is nymphaline — loose silk aggregations rather than the tight leaf-rolls of Hesperiidae. Spinose larval morphology and rapid development are both adaptations to the migratory ecological niche — predator avoidance by deterrence rather than concealment, and development speed matched to the generational turnover of the migration."
			},
			"inherited": null
		},
		{
			"from": "insects/vanessa-cardui",
			"to": "plants/centaurea-solstitialis",
			"label": "larva eats",
			"why": {
				"preschool": "The little spiky caterpillar lives in a messy silk tent on a thistle.",
				"elementary": "Painted lady caterpillars are spiky and dark with yellowish markings. They make loose silk-tent shelters on their host plants, feeding inside and venturing out to find new leaves. They develop quickly — from egg to pupa in less than a month in warm weather.",
				"secondary": "Vanessa cardui larvae are spine-bearing, dark, with variable yellow lateral markings; they construct loose silk-leaf shelters on the host plant and feed from within. Rapid development (2–4 weeks from hatch) supports the multiple-generation migration cycle.",
				"university": "Vanessa larval shelter-construction is nymphaline — loose silk aggregations rather than the tight leaf-rolls of Hesperiidae. Spinose larval morphology and rapid development are both adaptations to the migratory ecological niche — predator avoidance by deterrence rather than concealment, and development speed matched to the generational turnover of the migration."
			},
			"inherited": null
		},
		{
			"from": "insects/vanessa-cardui",
			"to": "plants/malva-parviflora",
			"label": "larva eats",
			"why": {
				"preschool": "The little spiky caterpillar lives in a messy silk tent on a thistle.",
				"elementary": "Painted lady caterpillars are spiky and dark with yellowish markings. They make loose silk-tent shelters on their host plants, feeding inside and venturing out to find new leaves. They develop quickly — from egg to pupa in less than a month in warm weather.",
				"secondary": "Vanessa cardui larvae are spine-bearing, dark, with variable yellow lateral markings; they construct loose silk-leaf shelters on the host plant and feed from within. Rapid development (2–4 weeks from hatch) supports the multiple-generation migration cycle.",
				"university": "Vanessa larval shelter-construction is nymphaline — loose silk aggregations rather than the tight leaf-rolls of Hesperiidae. Spinose larval morphology and rapid development are both adaptations to the migratory ecological niche — predator avoidance by deterrence rather than concealment, and development speed matched to the generational turnover of the migration."
			},
			"inherited": null
		},
		{
			"from": "insects/vanessa-cardui",
			"to": "plants/borago-officinalis",
			"label": "larva eats",
			"why": {
				"preschool": "The little spiky caterpillar lives in a messy silk tent on a thistle.",
				"elementary": "Painted lady caterpillars are spiky and dark with yellowish markings. They make loose silk-tent shelters on their host plants, feeding inside and venturing out to find new leaves. They develop quickly — from egg to pupa in less than a month in warm weather.",
				"secondary": "Vanessa cardui larvae are spine-bearing, dark, with variable yellow lateral markings; they construct loose silk-leaf shelters on the host plant and feed from within. Rapid development (2–4 weeks from hatch) supports the multiple-generation migration cycle.",
				"university": "Vanessa larval shelter-construction is nymphaline — loose silk aggregations rather than the tight leaf-rolls of Hesperiidae. Spinose larval morphology and rapid development are both adaptations to the migratory ecological niche — predator avoidance by deterrence rather than concealment, and development speed matched to the generational turnover of the migration."
			},
			"inherited": null
		},
		{
			"from": "insects/vanessa-cardui",
			"to": "plants/urtica-dioica",
			"label": "larva eats",
			"why": {
				"preschool": "The little spiky caterpillar lives in a messy silk tent on a thistle.",
				"elementary": "Painted lady caterpillars are spiky and dark with yellowish markings. They make loose silk-tent shelters on their host plants, feeding inside and venturing out to find new leaves. They develop quickly — from egg to pupa in less than a month in warm weather.",
				"secondary": "Vanessa cardui larvae are spine-bearing, dark, with variable yellow lateral markings; they construct loose silk-leaf shelters on the host plant and feed from within. Rapid development (2–4 weeks from hatch) supports the multiple-generation migration cycle.",
				"university": "Vanessa larval shelter-construction is nymphaline — loose silk aggregations rather than the tight leaf-rolls of Hesperiidae. Spinose larval morphology and rapid development are both adaptations to the migratory ecological niche — predator avoidance by deterrence rather than concealment, and development speed matched to the generational turnover of the migration."
			},
			"inherited": null
		}
	]
} satisfies RelationshipView;
