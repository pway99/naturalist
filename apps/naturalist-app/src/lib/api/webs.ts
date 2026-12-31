import { isPartial, loadGraph, type GraphAnswer } from './graph';

/** The webs already seen, so that moving back to one asks the server nothing. */
export class Webs {
	/** By the name asked (none is `''`) and by the web's own focus. Promises, so a fetch under way is shared. */
	readonly #kept = new Map<string, Promise<GraphAnswer>>();
	readonly #load: typeof loadGraph;

	constructor(load: typeof loadGraph = loadGraph) {
		this.#load = load;
	}

	/** The web around `focus`, or the one the server features when none is given. A refusal is not kept, nor a web with parts missing. */
	around(focus?: string, fetchFn?: typeof fetch): Promise<GraphAnswer> {
		const asked = focus ?? '';
		const kept = this.#kept.get(asked);
		if (kept) return kept;
		const answer = this.#load(focus, fetchFn).then((got) => {
			if (got.kind === 'view' && !isPartial(got.view)) this.#kept.set(got.view.focus, answer);
			else this.#kept.delete(asked);
			return got;
		});
		this.#kept.set(asked, answer);
		return answer;
	}
}

/** One for the tab, until it is reloaded. */
export const webs = new Webs();
