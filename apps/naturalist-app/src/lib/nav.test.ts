import { describe, expect, it } from 'vitest';
import { currentEntry, ENTRIES, MORE } from './nav.ts';

const labelAt = (path: string) => currentEntry(path)?.label;
const consoles = (entries: readonly object[]) =>
	entries.flatMap((entry) => ('console' in entry ? [String(entry.console)] : []));

describe('the menu', () => {
	it('lists its six entries in order', () => {
		expect(ENTRIES.map((entry) => entry.label)).toEqual([
			'Explore',
			'Places',
			'Garden',
			'Identify',
			'My journal',
			'More'
		]);
	});

	it.each([
		['/', 'Explore'],
		['/more', 'More'],
		['/insects', 'More'],
		['/insects/battus-philenor', 'More']
	])('marks for %s the entry it belongs to, %s', (path, label) => {
		expect(labelAt(path)).toBe(label);
	});

	it('marks none for a path no entry covers', () => {
		expect(labelAt('/insects-of-note')).toBeUndefined();
		expect(labelAt('/plants')).toBeUndefined();
	});

	it('sends the entries the app has no screen for to the console', () => {
		expect(consoles(ENTRIES)).toEqual(['/zones', '/garden', '/identify', '/journal']);
		expect(consoles(MORE)).toEqual(['/plants', '/arachnids', '/vertebrates', '/chemistry', '/soil', '/clades']);
	});
});
