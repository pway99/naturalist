import type { RelationshipView } from '../index';
import { pipevine } from './pipevine';

/**
 * The recorded pipevine web, plus what the recording happens not to hold: a neighbour not catalogued yet, by a link it
 * inherits from its family.
 */
export const pipevineWithUnknown = {
	...pipevine,
	nodes: [
		...pipevine.nodes,
		{
			id: 'insects/papilio-zelicaon',
			kind: 'insect',
			kindLabel: 'Insect',
			label: 'Papilio zelicaon',
			scientificName: null,
			description: null,
			known: false,
			focusable: true,
			url: null,
			photo: null,
			sightingUrl: '/journal/sightings/new?lookingFor=Papilio+zelicaon'
		}
	],
	links: [
		...pipevine.links,
		{
			from: 'insects/papilio-zelicaon',
			to: 'plants/aristolochia-californica',
			label: 'larva eats',
			why: null,
			inherited: 'Papilionidae'
		}
	],
	// the two answers no longer share a reason, so each has its own, as the server says it
	questions: pipevine.questions.map((question) =>
		question.key === 'larva-eats-to'
			? {
					...question,
					why: null,
					answers: [
						...question.answers.map((answer) => ({ ...answer, why: question.why })),
						{ id: 'insects/papilio-zelicaon', why: null, inherited: 'Papilionidae' }
					]
				}
			: question
	)
} satisfies RelationshipView;

/** A node of `view` by id; a test that names one that is not there fails here. */
export function nodeOf(view: RelationshipView, id: string) {
	const node = view.nodes.find((n) => n.id === id);
	if (!node) throw new Error(`no node ${id}`);
	return node;
}
