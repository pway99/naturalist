import { apiClient } from './client';
import type { Problem, RelationshipView } from './index';

/** What the home page can be handed: the web, no entry by that name, or a call that failed. */
export type GraphAnswer =
	| { kind: 'view'; view: RelationshipView }
	| { kind: 'not-found' }
	| { kind: 'failed'; problem?: Problem };

/**
 * The relationship web around `focus` (`<domain>/<slug>`), or around the entry the server features when none is
 * given: which one is the server's call.
 */
export async function loadGraph(focus?: string, fetchFn?: typeof fetch): Promise<GraphAnswer> {
	try {
		const { data, error, response } = await apiClient(fetchFn).GET('/api/v1/graph', {
			params: { query: focus === undefined ? {} : { focus } }
		});
		if (data) return { kind: 'view', view: data };
		if (response.status === 404) return { kind: 'not-found' };
		return { kind: 'failed', problem: error };
	} catch {
		return { kind: 'failed' };
	}
}
