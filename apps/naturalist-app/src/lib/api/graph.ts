import { failed, get } from './client';
import type { Problem, RelationshipView } from './index';

/** What the home page can be handed: the web, no entry by that name, or a call that failed. */
export type GraphAnswer =
	| { kind: 'view'; view: RelationshipView }
	| { kind: 'not-found' }
	| { kind: 'failed'; problem?: Problem };

/** Whether the server says that it could not gather all it knows. A server older than the client does not say. */
export function isPartial(view: RelationshipView): boolean {
	return view.complete === false;
}

/**
 * The relationship web around `focus` (`<domain>/<slug>`), or around the entry the server features when none is
 * given: which one is the server's call.
 */
export async function loadGraph(focus?: string, fetchFn?: typeof fetch): Promise<GraphAnswer> {
	try {
		const answer = await get('/api/v1/graph', { query: focus === undefined ? {} : { focus } }, fetchFn);
		if (answer.data) return { kind: 'view', view: answer.data };
		if (answer.status === 404) return { kind: 'not-found' };
		return failed(answer.problem);
	} catch {
		return { kind: 'failed' };
	}
}
