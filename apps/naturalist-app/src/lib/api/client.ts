import type { ProblemDetail, Routes } from './schema';

/** What a path or a query can carry; a null or missing query value is left out. */
type Values = Record<string, string | number | boolean | null | undefined>;

/** What a call answers: the data of a success, or the problem of a refusal when the body holds one. */
export type Answer<T> = { status: number; data: T } | { status: number; data?: never; problem?: ProblemDetail };

/**
 * The one call of the API (ADR-030 D4, D5). The routes are the OpenAPI document's, `/api/v1/...`, on the page's own
 * origin, so the session cookie goes with every call (D8). `fetch` is read at call time, so a test can stub it, and a
 * SvelteKit `load` can hand its own. A network failure, or a success that is not JSON, throws.
 */
export async function get<R extends keyof Routes>(
	route: R,
	takes: Routes[R]['takes'],
	fetchFn: typeof fetch = globalThis.fetch
): Promise<Answer<Routes[R]['answer']>> {
	const { path = {}, query = {} }: { path?: Values; query?: Values } = takes;
	const filled = route.replace(/\{(\w+)\}/g, (_, name: string) => encodeURIComponent(String(path[name])));
	const url = new URL(filled, globalThis.location.origin);
	for (const [name, value] of Object.entries(query)) {
		if (value !== null && value !== undefined) url.searchParams.set(name, String(value));
	}

	const response = await fetchFn(new Request(url));
	const { status } = response;
	if (response.ok) return { status, data: (await response.json()) as Routes[R]['answer'] };
	const problem = await problemOf(response);
	return problem ? { status, problem } : { status };
}

/** The failed state of a screen's answer, with the problem when there is one. */
export function failed(problem?: ProblemDetail): { kind: 'failed'; problem?: ProblemDetail } {
	return problem ? { kind: 'failed', problem } : { kind: 'failed' };
}

/** The problem a refusal carries, or none: a proxy's error page is not one. */
async function problemOf(response: Response): Promise<ProblemDetail | undefined> {
	try {
		return (await response.json()) as ProblemDetail;
	} catch {
		return undefined;
	}
}
