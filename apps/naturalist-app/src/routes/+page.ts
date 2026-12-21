import { loadGraph } from '#lib/api/index.ts';
import type { PageLoad } from './$types';

// The focus is in the URL, so a refresh and the back button keep it; with none, the server picks.
export const load: PageLoad = ({ url, fetch }) => ({
	graph: loadGraph(url.searchParams.get('focus') ?? undefined, fetch)
});
