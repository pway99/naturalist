import type { CluesView } from '../index';

/**
 * A real answer of `GET /api/v1/clues?focus=insects/battus-philenor`, recorded once from the management console's test
 * context, over the test catalogue and EOL's sample records. `satisfies` makes a schema change that breaks it fail
 * `npm run check`.
 */
export const battusClues = {
	"focus": "insects/battus-philenor",
	"clues": [
		{
			"kind": "eaten-by",
			"prompt": {
				"preschool": "Something with eight legs was found eating one. What was it?",
				"elementary": "Something with eight legs has been recorded eating one. What was it?",
				"secondary": "An arachnid has been recorded feeding on it. What was it?",
				"university": "An arachnid (Arachnida) is on record as a consumer of this species. Which?"
			},
			"answer": {
				"id": "arachnids/argiope-aurantia",
				"url": "/arachnids/argiope-aurantia",
				"focusable": false,
				"label": "Black-and-yellow Garden Spider",
				"scientificName": "Argiope aurantia",
				"says": {
					"preschool": "It was found eating one.",
					"elementary": "It has been recorded eating one.",
					"secondary": "It has been recorded feeding on this species.",
					"university": "Recorded as a consumer of this species."
				},
				"records": 1,
				"invitation": null,
				"credit": {
					"original": "iNaturalist observation 123310333",
					"originalLink": "https://www.inaturalist.org/observations/123310333",
					"collector": "Global Biotic Interactions (Poelen et al., 2014)",
					"collectorLink": "https://doi.org/10.1016/j.ecoinf.2014.08.005",
					"record": "https://eol.org/records/R20-PK130045329"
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
				"id": null,
				"url": null,
				"focusable": false,
				"label": "Helianthus annuus",
				"scientificName": "Helianthus annuus",
				"says": {
					"preschool": "It was found on this flower.",
					"elementary": "It has been recorded at these flowers.",
					"secondary": "It has been recorded visiting these flowers.",
					"university": "Floral visits to this plant are on record."
				},
				"records": 1,
				"invitation": {
					"preschool": "This one is not in our book yet. Do any live near you?",
					"elementary": "Not catalogued yet. Does it live near you?",
					"secondary": "Not catalogued yet. A sighting would be the first here.",
					"university": "Not catalogued yet. A sighting would be its first record here."
				},
				"credit": {
					"original": "iNaturalist observation 15439893",
					"originalLink": "https://www.inaturalist.org/observations/15439893",
					"collector": "Global Biotic Interactions (Poelen et al., 2014)",
					"collectorLink": "https://doi.org/10.1016/j.ecoinf.2014.08.005",
					"record": "https://eol.org/records/R20-PK128670744"
				}
			}
		},
		{
			"kind": "young-on",
			"prompt": {
				"preschool": "Its babies were found on a plant. Which one?",
				"elementary": "Its young have been recorded on a plant. Which one?",
				"secondary": "Its larvae have been recorded on a plant. Which one?",
				"university": "A larval host plant is on record. Which?"
			},
			"answer": {
				"id": null,
				"url": null,
				"focusable": false,
				"label": "Aristolochia erecta",
				"scientificName": "Aristolochia erecta",
				"says": {
					"preschool": "Its babies were found on this plant.",
					"elementary": "Its young have been recorded on this plant.",
					"secondary": "Its larvae have been recorded on this plant.",
					"university": "Recorded as a larval host plant."
				},
				"records": 1,
				"invitation": {
					"preschool": "This one is not in our book yet. Do any live near you?",
					"elementary": "Not catalogued yet. Does it live near you?",
					"secondary": "Not catalogued yet. A sighting would be the first here.",
					"university": "Not catalogued yet. A sighting would be its first record here."
				},
				"credit": {
					"original": "Gaden S. Robinson; Phillip R. Ackery; Ian Kitching; George W Beccaloni; Luis M. Hernández (2023). HOSTS (from HOSTS - a Database of the World's Lepidopteran Hostplants) [Data set resource]. Natural History Museum. https://data.nhm.ac.uk/dataset/hosts/resource/877f387a-36a3-486c-a0c1-b8d5fb69f85a via Natural History Museum (2023). Data Portal query on 1 resources created at 2023-05-24 11:19:42.032183 PID https://doi.org/10.5519/qd.bsucrxdz",
					"originalLink": "https://doi.org/10.5519/qd.bsucrxdz",
					"collector": "Global Biotic Interactions (Poelen et al., 2014)",
					"collectorLink": "https://doi.org/10.1016/j.ecoinf.2014.08.005",
					"record": "https://eol.org/records/R20-PK131170444"
				}
			}
		}
	],
	"complete": true
} satisfies CluesView;
