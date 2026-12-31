import type { Description } from '#lib/api/index.ts';

// What the app says where the catalogue has little to say, in the words Pat approved (step 3 plan, choice 2).

/** An entry with no links. */
export const NOT_EXPLORED: Description = {
	preschool: "We don't know who it lives with yet.",
	elementary: 'This one is not explored yet.',
	secondary: 'No links are recorded for it yet.',
	university: 'No relationships are catalogued for it yet.'
};

/** When the server could not gather all it knows: what is missing on the screen is no fact about the entry. At every level. */
export const NOT_ALL_HERE = 'Some of what we know about it could not be loaded just now. Try again in a moment.';

/** After `NOT_EXPLORED`, for an entry a naturalist can record seeing. */
export const WATCH_ONE: Description = {
	preschool: 'Watch one! What is it doing?',
	elementary: 'Watch one for a while. What does it eat, and who visits it?',
	secondary: 'Watch one, and note what it feeds on and what visits it.',
	university: 'A timed watch of its feeding and its visitors would be a first record.'
};

/** An entry other entries name, and the catalogue does not describe. */
export const NOT_CATALOGUED: Description = {
	preschool: 'This one is not in our book yet. Can you find one?',
	elementary: 'Not catalogued yet. We know what it is linked to, and little more.',
	secondary: 'Not catalogued yet. We hold its name and its links, but no description.',
	university: 'Not catalogued yet. Only its name and its links are held.'
};
