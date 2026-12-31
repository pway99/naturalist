import type { CluesView } from '../index';

/**
 * A real answer of `GET /api/v1/clues?focus=insects/apis-mellifera`, recorded once from the management console's test
 * context, over the test catalogue and EOL's sample records. `satisfies` makes a schema change that breaks it fail
 * `npm run check`.
 */
export const apisClues = {
	"focus": "insects/apis-mellifera",
	"clues": [
		{
			"kind": "eaten-by",
			"prompt": {
				"preschool": "Something with scales was found eating one. What was it?",
				"elementary": "Something with scales has been recorded eating one. What was it?",
				"secondary": "A reptile has been recorded feeding on it. What was it?",
				"university": "A reptile (Reptilia) is on record as a consumer of this species. Which?"
			},
			"answer": {
				"id": "vertebrates/sceloporus-occidentalis",
				"url": "/vertebrates/sceloporus-occidentalis",
				"focusable": false,
				"label": "blue-belly",
				"scientificName": "Sceloporus occidentalis",
				"says": {
					"preschool": "It was found eating one.",
					"elementary": "It has been recorded eating one.",
					"secondary": "It has been recorded feeding on this species.",
					"university": "Recorded as a consumer of this species."
				},
				"records": 1,
				"invitation": null,
				"credit": {
					"original": "iNaturalist observation 148794554",
					"originalLink": "https://www.inaturalist.org/observations/148794554",
					"collector": "Global Biotic Interactions (Poelen et al., 2014)",
					"collectorLink": "https://doi.org/10.1016/j.ecoinf.2014.08.005",
					"record": "https://eol.org/records/R20-PK129961977"
				}
			}
		},
		{
			"kind": "flowers",
			"prompt": {
				"preschool": "It was found on a flower. Which one?",
				"elementary": "It has been recorded at a flower. Which one?",
				"secondary": "It has been recorded visiting a plant's flowers. Which plant?",
				"university": "A floral visit is on record. To which plant?"
			},
			"answer": {
				"id": "plants/trifolium-repens",
				"url": "/plants/trifolium-repens",
				"focusable": true,
				"label": "Dutch clover",
				"scientificName": "Trifolium repens",
				"says": {
					"preschool": "It was found on this flower.",
					"elementary": "It has been recorded at these flowers.",
					"secondary": "It has been recorded visiting these flowers.",
					"university": "Floral visits to this plant are on record."
				},
				"records": 1,
				"invitation": null,
				"credit": {
					"original": "iNaturalist observation 10453787",
					"originalLink": "https://www.inaturalist.org/observations/10453787",
					"collector": "Global Biotic Interactions (Poelen et al., 2014)",
					"collectorLink": "https://doi.org/10.1016/j.ecoinf.2014.08.005",
					"record": "https://eol.org/records/R20-PK128657324"
				}
			}
		},
		{
			"kind": "eaten-by",
			"prompt": {
				"preschool": "Something with eight legs was found eating one. What was it?",
				"elementary": "Something with eight legs has been recorded eating one. What was it?",
				"secondary": "An arachnid has been recorded feeding on it. What was it?",
				"university": "An arachnid (Arachnida) is on record as a consumer of this species. Which?"
			},
			"answer": {
				"id": "arachnids/phidippus-audax",
				"url": "/arachnids/phidippus-audax",
				"focusable": false,
				"label": "Bold Jumping Spider",
				"scientificName": "Phidippus audax",
				"says": {
					"preschool": "It was found eating one.",
					"elementary": "It has been recorded eating one.",
					"secondary": "It has been recorded feeding on this species.",
					"university": "Recorded as a consumer of this species."
				},
				"records": 1,
				"invitation": null,
				"credit": {
					"original": "iNaturalist observation 188437984",
					"originalLink": "https://www.inaturalist.org/observations/188437984",
					"collector": "Global Biotic Interactions (Poelen et al., 2014)",
					"collectorLink": "https://doi.org/10.1016/j.ecoinf.2014.08.005",
					"record": "https://eol.org/records/R20-PK129986681"
				}
			}
		}
	],
	"complete": true
} satisfies CluesView;
