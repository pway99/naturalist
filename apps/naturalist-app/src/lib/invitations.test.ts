import { expect, it } from 'vitest';
import { DEPTHS } from './depth.ts';
import { NOT_CATALOGUED, NOT_EXPLORED, WATCH_ONE } from './invitations.ts';

it('has the words approved for each level', () => {
	expect(DEPTHS.map(({ key }) => [NOT_EXPLORED[key], WATCH_ONE[key], NOT_CATALOGUED[key]])).toEqual([
		[
			"We don't know who it lives with yet.",
			'Watch one! What is it doing?',
			'This one is not in our book yet. Can you find one?'
		],
		[
			'This one is not explored yet.',
			'Watch one for a while. What does it eat, and who visits it?',
			'Not catalogued yet. We know what it is linked to, and little more.'
		],
		[
			'No links are recorded for it yet.',
			'Watch one, and note what it feeds on and what visits it.',
			'Not catalogued yet. We hold its name and its links, but no description.'
		],
		[
			'No relationships are catalogued for it yet.',
			'A timed watch of its feeding and its visitors would be a first record.',
			'Not catalogued yet. Only its name and its links are held.'
		]
	]);
});
