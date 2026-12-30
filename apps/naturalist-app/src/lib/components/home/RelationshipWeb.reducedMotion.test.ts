import { render, screen } from '@testing-library/svelte';
import { describe, expect, it, vi } from 'vitest';
import { battusWeb } from '#lib/api/fixtures/battus-web.ts';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import RelationshipWeb from './RelationshipWeb.svelte';

// The reader asked for reduced motion. Svelte reads the query once, when svelte/motion loads, so it is answered
// before any import, in a file of its own.
vi.hoisted(() => {
	Object.defineProperty(window, 'matchMedia', {
		configurable: true,
		value: (query: string) => ({
			matches: query.includes('prefers-reduced-motion'),
			media: query,
			onchange: null,
			addEventListener: () => {},
			removeEventListener: () => {},
			addListener: () => {},
			removeListener: () => {},
			dispatchEvent: () => false
		})
	});
});

describe('RelationshipWeb under reduced motion', () => {
	it('marks the selected links and moves nothing', () => {
		const { container } = render(RelationshipWeb, { view: pipevine, selected: pipevine.focus, onchoose: () => {} });

		expect(container.querySelectorAll('line.active').length).toBeGreaterThan(0);
		expect(container.querySelectorAll('line.animated').length).toBe(0);
	});

	it('puts the chosen node in the centre at once', async () => {
		const { rerender } = render(RelationshipWeb, { view: battusWeb, selected: battusWeb.focus, onchoose: () => {} });

		await rerender({ view: pipevine, selected: pipevine.focus });

		const vine = screen.getByRole('button', { name: "Plant: California Dutchman's pipe" });
		expect(vine.getAttribute('transform')).toBe('translate(320 226)');
	});
});
