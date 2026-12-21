import { fireEvent, render, screen } from '@testing-library/svelte';
import { describe, expect, it, vi } from 'vitest';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import { pipevineWithUnknown } from '#lib/api/fixtures/variants.ts';
import Home from './Home.svelte';
import RelationshipWeb from './RelationshipWeb.svelte';

// Svelte reads the reduced-motion query once, when svelte/motion loads, so it is answered before any import.
vi.hoisted(() => {
	Object.defineProperty(window, 'matchMedia', {
		configurable: true,
		value: (query: string) => ({
			matches: false,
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

describe('RelationshipWeb', () => {
	it('draws every node, with a name', () => {
		render(RelationshipWeb, { view: pipevine, selected: pipevine.focus });

		for (const node of pipevine.nodes) {
			expect(screen.getByRole('button', { name: `${node.kindLabel}: ${node.label}` })).toBeTruthy();
		}
	});

	it('draws an uncatalogued node dashed, and names it so', () => {
		render(RelationshipWeb, { view: pipevineWithUnknown, selected: pipevine.focus });

		const unknown = screen.getByRole('button', { name: /Papilio zelicaon, not catalogued yet/ });
		expect(unknown.classList.contains('unknown')).toBe(true);
	});

	it('selecting a node swaps the side card', async () => {
		render(Home, { view: pipevine });
		expect(screen.getByRole('heading', { level: 2 }).textContent).toBe("California Dutchman's pipe");

		await fireEvent.click(screen.getByRole('button', { name: 'Insect: Pipevine Swallowtail' }));

		expect(screen.getByRole('heading', { level: 2 }).textContent).toBe('Pipevine Swallowtail');
	});

	it('a node is selected from the keyboard too', async () => {
		render(Home, { view: pipevine });

		await fireEvent.keyDown(screen.getByRole('button', { name: 'Compound: Aristolochic Acid I' }), { key: 'Enter' });

		expect(screen.getByRole('heading', { level: 2 }).textContent).toBe('Aristolochic Acid I');
	});

	it('"Follow this thread" asks for the new focus in the URL', async () => {
		render(Home, { view: pipevine });

		await fireEvent.click(screen.getByRole('button', { name: 'Insect: Pipevine Swallowtail' }));

		const follow = screen.getByRole('link', { name: 'Follow this thread' });
		expect(follow.getAttribute('href')).toMatch(/\?focus=insects%2Fbattus-philenor$/);
	});

	it("animates the selected node's links", () => {
		const { container } = render(RelationshipWeb, { view: pipevine, selected: pipevine.focus });

		expect(container.querySelectorAll('line.animated').length).toBeGreaterThan(0);
	});
});
