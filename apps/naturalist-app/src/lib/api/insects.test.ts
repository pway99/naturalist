import { afterEach, describe, expect, it, vi } from 'vitest';
import { battus } from './fixtures/battus';
import { orders } from './fixtures/orders';
import { loadInsectOrders, loadInsectSpecies } from './insects';

function answering(status: number, body: unknown, contentType = 'application/json') {
	return vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
		void input;
		void init;
		return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } });
	});
}

describe('loadInsectSpecies', () => {
	afterEach(() => vi.unstubAllGlobals());

	it('asks for the species by its slug', async () => {
		const fetch = answering(200, battus);
		vi.stubGlobal('fetch', fetch);

		expect(await loadInsectSpecies('battus-philenor')).toEqual({ kind: 'card', card: battus });
		const input = fetch.mock.calls[0]?.[0];
		if (!(input instanceof Request)) throw new Error('fetch was not called with a Request');
		expect(new URL(input.url).pathname).toBe('/api/v1/insects/species/battus-philenor');
	});

	it('turns a 404 problem into the not-found state', async () => {
		vi.stubGlobal('fetch', answering(404, { status: 404, title: 'Not Found' }, 'application/problem+json'));

		expect(await loadInsectSpecies('unobtainium-moth')).toEqual({ kind: 'not-found' });
	});

	it('reports any other refusal as a failure, with its problem', async () => {
		const problem = { status: 500, title: 'Internal Server Error' };
		vi.stubGlobal('fetch', answering(500, problem, 'application/problem+json'));

		expect(await loadInsectSpecies('battus-philenor')).toEqual({ kind: 'failed', problem });
	});

	it('reports a network failure as a failure', async () => {
		vi.stubGlobal('fetch', vi.fn(async () => Promise.reject(new TypeError('offline'))));

		expect(await loadInsectSpecies('battus-philenor')).toEqual({ kind: 'failed' });
	});
});

describe('loadInsectOrders', () => {
	afterEach(() => vi.unstubAllGlobals());

	it('asks for the page it is given', async () => {
		const fetch = answering(200, orders);
		vi.stubGlobal('fetch', fetch);

		expect(await loadInsectOrders(1)).toEqual({ kind: 'orders', view: orders });
		const input = fetch.mock.calls[0]?.[0];
		if (!(input instanceof Request)) throw new Error('fetch was not called with a Request');
		const url = new URL(input.url);
		expect(url.pathname).toBe('/api/v1/insects/orders');
		expect(url.searchParams.get('page')).toBe('1');
	});

	it('reports a refusal as a failure, with its problem', async () => {
		const problem = { status: 500, title: 'Internal Server Error' };
		vi.stubGlobal('fetch', answering(500, problem, 'application/problem+json'));

		expect(await loadInsectOrders(0)).toEqual({ kind: 'failed', problem });
	});

	it('reports a network failure as a failure', async () => {
		vi.stubGlobal('fetch', vi.fn(async () => Promise.reject(new TypeError('offline'))));

		expect(await loadInsectOrders(0)).toEqual({ kind: 'failed' });
	});
});
