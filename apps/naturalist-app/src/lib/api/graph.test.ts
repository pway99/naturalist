import { afterEach, describe, expect, it, vi } from 'vitest';
import { pipevine } from './fixtures/pipevine';
import { loadGraph } from './graph';

function answering(status: number, body: unknown, contentType = 'application/json') {
	return vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
		void input;
		void init;
		return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } });
	});
}

/** The URL of the first call: openapi-fetch hands `fetch` a Request. */
function calledUrl(fetch: ReturnType<typeof answering>): URL {
	const input = fetch.mock.calls[0]?.[0];
	if (!(input instanceof Request)) throw new Error('fetch was not called with a Request');
	return new URL(input.url);
}

describe('loadGraph', () => {
	afterEach(() => vi.unstubAllGlobals());

	it('asks for the focus it is given', async () => {
		const fetch = answering(200, pipevine);
		vi.stubGlobal('fetch', fetch);

		const answer = await loadGraph('plants/aristolochia-californica');

		expect(answer).toEqual({ kind: 'view', view: pipevine });
		const url = calledUrl(fetch);
		expect(url.pathname).toBe('/api/v1/graph');
		expect(url.searchParams.get('focus')).toBe('plants/aristolochia-californica');
	});

	it('leaves the focus to the server when none is given', async () => {
		const fetch = answering(200, pipevine);
		vi.stubGlobal('fetch', fetch);

		await loadGraph();

		expect(calledUrl(fetch).searchParams.has('focus')).toBe(false);
	});

	it('turns a 404 problem into the not-found state', async () => {
		vi.stubGlobal(
			'fetch',
			answering(404, { status: 404, title: 'Not Found' }, 'application/problem+json')
		);

		expect(await loadGraph('insects/unobtainium')).toEqual({ kind: 'not-found' });
	});

	it('reports any other refusal as a failure, with its problem', async () => {
		const problem = { status: 500, title: 'Internal Server Error' };
		vi.stubGlobal('fetch', answering(500, problem, 'application/problem+json'));

		expect(await loadGraph()).toEqual({ kind: 'failed', problem });
	});

	it('reports a network failure as a failure', async () => {
		vi.stubGlobal(
			'fetch',
			vi.fn(async () => {
				throw new TypeError('offline');
			})
		);

		expect(await loadGraph()).toEqual({ kind: 'failed' });
	});

	it('uses the fetch it is handed', async () => {
		const handed = answering(200, pipevine);

		await loadGraph(undefined, handed);

		expect(handed).toHaveBeenCalledOnce();
	});
});
