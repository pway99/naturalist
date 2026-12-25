import { describe, expect, it } from 'vitest';
import { loadStructure } from './structures';

const url = '/chemistry/thymol/structure.sdf';

describe('loadStructure', () => {
	it('answers the molfile', async () => {
		expect(await loadStructure(url, async () => new Response('V2000'))).toBe('V2000');
	});

	it('answers none for a compound without a model', async () => {
		expect(await loadStructure(url, async () => new Response('', { status: 404 }))).toBeNull();
	});

	it('does not take a sign-in page for a molecule', async () => {
		const page = new Response('<!DOCTYPE html>');
		Object.defineProperty(page, 'redirected', { value: true });

		expect(await loadStructure(url, async () => page)).toBeNull();
	});

	it('answers none when the network fails', async () => {
		expect(
			await loadStructure(url, async () => {
				throw new TypeError('offline');
			})
		).toBeNull();
	});
});
