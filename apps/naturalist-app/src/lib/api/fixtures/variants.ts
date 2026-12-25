import type { RelationshipView } from '../index';
import { pipevine } from './pipevine';

/**
 * The recorded pipevine web, plus what the recording happens not to hold: a neighbour not catalogued yet, and a link
 * the swallowtail inherits from its family.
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
			photo: null
		}
	],
	links: [
		...pipevine.links,
		{
			from: 'insects/papilio-zelicaon',
			to: 'plants/aristolochia-californica',
			label: 'is warned off by',
			why: null,
			inherited: 'Papilionidae'
		}
	]
} satisfies RelationshipView;

/** A node of `view` by id; a test that names one that is not there fails here. */
export function nodeOf(view: RelationshipView, id: string) {
	const node = view.nodes.find((n) => n.id === id);
	if (!node) throw new Error(`no node ${id}`);
	return node;
}
