import type { Stop } from '#lib/trail.ts';

// See https://svelte.dev/docs/kit/types#app.d.ts
declare global {
	namespace App {
		interface PageState {
			/** The stops before this one, oldest first. The browser keeps them with each step of its history. */
			trail?: Stop[];
		}
	}
}

export {};
