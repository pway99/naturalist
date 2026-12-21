import type { Description } from '#lib/api/index.ts';

/** The four reading depths, in the client's words (design Q5); the keys are `Description`'s fields. */
export const DEPTHS = [
	{ key: 'preschool', label: 'Wonder', ages: 'under 6' },
	{ key: 'elementary', label: 'Relationships', ages: '6 to 11' },
	{ key: 'secondary', label: 'How it works', ages: '12 to 18' },
	{ key: 'university', label: 'Science', ages: '18 and up' }
] as const satisfies readonly { key: keyof Description; label: string; ages: string }[];

export type Depth = (typeof DEPTHS)[number]['key'];

/** The depth a reader starts on, as the console's home page has it. */
export const DEFAULT_DEPTH: Depth = 'elementary';
