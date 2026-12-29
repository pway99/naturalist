import { describe, expect, it } from 'vitest';
import { currentEntry, ENTRIES } from './nav.ts';

const labelAt = (path: string) => currentEntry(path)?.label;

describe('the menu', () => {
	it('lists the eleven entries in the mockups’ order', () => {
		expect(ENTRIES.map((entry) => entry.label)).toEqual([
			'Home',
			'Identify',
			'Garden',
			'Soil',
			'Plants',
			'Insects',
			'Arachnids',
			'Chemistry',
			'Zones',
			'My journal',
			'Library'
		]);
	});

	it('marks the entry a path belongs to', () => {
		expect(labelAt('/')).toBe('Home');
		expect(labelAt('/insects')).toBe('Insects');
		expect(labelAt('/insects/battus-philenor')).toBe('Insects');
	});

	it('marks none for a path no entry covers', () => {
		expect(labelAt('/insects-of-note')).toBeUndefined();
		expect(labelAt('/plants')).toBeUndefined();
	});

	it('sends the entries the app has no screen for to the console', () => {
		const addresses = ENTRIES.flatMap((entry) => ('console' in entry ? [entry.console] : []));
		expect(addresses).toHaveLength(9);
		for (const address of addresses) expect(address).toMatch(/^\/(?!\/|app(\/|$))/);
	});
});
