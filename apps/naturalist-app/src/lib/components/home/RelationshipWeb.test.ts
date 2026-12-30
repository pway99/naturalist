import { fireEvent, render, screen, within } from '@testing-library/svelte';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import { pipevineWithUnknown } from '#lib/api/fixtures/variants.ts';
import Home from './Home.svelte';
import RelationshipWeb from './RelationshipWeb.svelte';

// Svelte reads the reduced-motion query once, when svelte/motion loads, so it is answered before any import. The width
// query is read by each web as it is drawn, so a test may set `phone` first.
const screenSize = vi.hoisted(() => {
	const size = { phone: false };
	Object.defineProperty(window, 'matchMedia', {
		configurable: true,
		value: (query: string) => ({
			matches: size.phone && query === '(max-width: 40rem)',
			media: query,
			onchange: null,
			addEventListener: () => {},
			removeEventListener: () => {},
			addListener: () => {},
			removeListener: () => {},
			dispatchEvent: () => false
		})
	});
	return size;
});

afterEach(() => (screenSize.phone = false));

describe('RelationshipWeb', () => {
	it('draws a long name in lines, and says it whole', () => {
		render(RelationshipWeb, { view: pipevine, selected: pipevine.focus });

		const node = screen.getByRole('button', { name: "Plant: California Dutchman's pipe" });
		expect([...node.querySelectorAll('tspan')].map((line) => line.textContent)).toEqual([
			'California',
			"Dutchman's",
			'pipe'
		]);
		const swallowtail = screen.getByRole('button', { name: 'Insect: Pipevine Swallowtail' });
		expect([...swallowtail.querySelectorAll('tspan')].map((line) => line.textContent)).toEqual(['Pipevine', 'Swallowtail']);
	});

	it.each([
		{ phone: true, viewBox: '0 0 340 520' },
		{ phone: false, viewBox: '0 0 640 480' }
	])('takes the shape of the screen: phone $phone, $viewBox', ({ phone, viewBox }) => {
		screenSize.phone = phone;
		const { container } = render(RelationshipWeb, { view: pipevine, selected: pipevine.focus });

		expect(container.querySelector('svg.web')?.getAttribute('viewBox')).toBe(viewBox);
	});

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
		expect(within(screen.getByRole('article')).getByRole('heading', { level: 2 }).textContent).toBe("California Dutchman's pipe");

		await fireEvent.click(screen.getByRole('button', { name: 'Insect: Pipevine Swallowtail' }));

		expect(within(screen.getByRole('article')).getByRole('heading', { level: 2 }).textContent).toBe('Pipevine Swallowtail');
	});

	it('a node is selected from the keyboard too', async () => {
		render(Home, { view: pipevine });

		await fireEvent.keyDown(screen.getByRole('button', { name: 'Compound: Aristolochic Acid I' }), { key: 'Enter' });

		expect(within(screen.getByRole('article')).getByRole('heading', { level: 2 }).textContent).toBe('Aristolochic Acid I');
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
