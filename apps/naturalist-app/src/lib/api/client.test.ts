import { describe, expect, it, vi } from 'vitest';
import { get } from './client';
import { battus } from './fixtures/battus';

function answering(status: number, body: string) {
	return vi.fn(async (input: RequestInfo | URL) => {
		void input;
		return new Response(body, { status });
	});
}

/** The URL of the one call: `get` hands `fetch` a Request. */
function calledUrl(fetch: ReturnType<typeof answering>): string {
	const input = fetch.mock.calls[0]?.[0];
	if (!(input instanceof Request)) throw new Error('fetch was not called with a Request');
	return input.url.replace(globalThis.location.origin, '');
}

describe('get', () => {
	it('escapes what it puts in the path', async () => {
		const fetch = answering(200, JSON.stringify(battus));

		await get('/api/v1/insects/species/{slug}', { path: { slug: 'a/b?c d' } }, fetch);

		expect(calledUrl(fetch)).toBe('/api/v1/insects/species/a%2Fb%3Fc%20d');
	});

	it('escapes the query', async () => {
		const fetch = answering(200, '{}');

		await get('/api/v1/graph', { query: { focus: 'plants/a&b=c' } }, fetch);

		expect(calledUrl(fetch)).toBe('/api/v1/graph?focus=plants%2Fa%26b%3Dc');
	});

	it('leaves out a query value that is null, and keeps zero', async () => {
		const none = answering(200, '{}');
		const zero = answering(200, '{}');

		await get('/api/v1/graph', { query: { focus: null } }, none);
		await get('/api/v1/insects/orders', { query: { page: 0 } }, zero);

		expect(calledUrl(none)).toBe('/api/v1/graph');
		expect(calledUrl(zero)).toBe('/api/v1/insects/orders?page=0');
	});

	it('answers the data of a 200', async () => {
		const answer = await get('/api/v1/graph', { query: {} }, answering(200, '{"focus":"x"}'));

		expect(answer).toEqual({ status: 200, data: { focus: 'x' } });
	});

	it('answers the problem of a refusal', async () => {
		const answer = await get('/api/v1/graph', { query: {} }, answering(400, '{"title":"Bad Request"}'));

		expect(answer).toEqual({ status: 400, problem: { title: 'Bad Request' } });
	});

	it('answers a refusal without a problem when the body is not one', async () => {
		const answer = await get('/api/v1/graph', { query: {} }, answering(502, '<html>Bad gateway</html>'));

		expect(answer).toEqual({ status: 502 });
	});

	it('fails on a 200 that is not JSON, such as a sign-in page', async () => {
		await expect(get('/api/v1/graph', { query: {} }, answering(200, '<!DOCTYPE html>'))).rejects.toThrow();
	});
});
