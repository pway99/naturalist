import type { Description } from '#lib/api/index.ts';

/** The four reading levels, in the client's words (design Q5); the keys are `Description`'s fields. */
export const DEPTHS = [
	{ key: 'preschool', label: 'Wonder' },
	{ key: 'elementary', label: 'Relationships' },
	{ key: 'secondary', label: 'How it works' },
	{ key: 'university', label: 'Science' }
] as const satisfies readonly { key: keyof Description; label: string }[];

export type Depth = (typeof DEPTHS)[number]['key'];

/** The level a reader starts on, as the console's home page has it. */
export const DEFAULT_DEPTH: Depth = 'elementary';

/** Whether a stored word is one of the four. */
export const isDepth = (word: string | null): word is Depth => DEPTHS.some(({ key }) => key === word);
