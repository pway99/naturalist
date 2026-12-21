import createClient from 'openapi-fetch';
import type { paths } from './schema';

/**
 * The one client of the API (ADR-030 D4, D5). The paths are the OpenAPI document's, `/api/v1/...`, on the page's
 * own origin, so the session cookie goes with every call (D8). `fetch` is read at call time, so a test can stub it,
 * and a SvelteKit `load` can hand its own.
 */
export function apiClient(fetchFn: typeof fetch = (input, init) => globalThis.fetch(input, init)) {
	return createClient<paths>({ baseUrl: globalThis.location.origin, fetch: fetchFn });
}
