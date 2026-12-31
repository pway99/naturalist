import { DEFAULT_DEPTH, isDepth, type Depth } from './depth.ts';

const KEY = 'naturalist.level';

type Store = Pick<Storage, 'getItem' | 'setItem'>;

/** What `use` answers, or null where the browser refuses its storage: the level then lasts as long as the page. */
function allowed<T>(use: () => T): T | null {
	try {
		return use();
	} catch {
		return null;
	}
}

/** The reading level, one for every screen, remembered on this device. */
export class Reading {
	readonly #storage: Store | null;
	#depth: Depth = $state(DEFAULT_DEPTH);

	constructor(storage?: Store) {
		// naming the browser's storage already throws where it is blocked
		this.#storage = storage ?? allowed(() => globalThis.localStorage);
		const stored = allowed(() => this.#storage?.getItem(KEY) ?? null);
		if (isDepth(stored)) this.#depth = stored;
	}

	get depth(): Depth {
		return this.#depth;
	}

	set depth(value: Depth) {
		this.#depth = value;
		allowed(() => this.#storage?.setItem(KEY, value));
	}
}

/** One for the app. */
export const reading = new Reading();
