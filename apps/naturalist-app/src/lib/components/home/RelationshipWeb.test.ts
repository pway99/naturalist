import { fireEvent, render, screen, waitFor } from '@testing-library/svelte';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { battusWeb } from '#lib/api/fixtures/battus-web.ts';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import { pipevineWithUnknown } from '#lib/api/fixtures/variants.ts';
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
		render(RelationshipWeb, { view: pipevine, selected: pipevine.focus, onchoose: () => {} });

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
		const { container } = render(RelationshipWeb, { view: pipevine, selected: pipevine.focus, onchoose: () => {} });

		expect(container.querySelector('svg.web')?.getAttribute('viewBox')).toBe(viewBox);
	});

	it('draws every node, with a name', () => {
		render(RelationshipWeb, { view: pipevine, selected: pipevine.focus, onchoose: () => {} });

		for (const node of pipevine.nodes) {
			expect(screen.getByRole('button', { name: `${node.kindLabel}: ${node.label}` })).toBeTruthy();
		}
	});

	it('draws an uncatalogued node dashed, and names it so', () => {
		render(RelationshipWeb, { view: pipevineWithUnknown, selected: pipevine.focus, onchoose: () => {} });

		const unknown = screen.getByRole('button', { name: /Papilio zelicaon, not catalogued yet/ });
		expect(unknown.classList.contains('unknown')).toBe(true);
	});

	it("animates the selected node's links", () => {
		const { container } = render(RelationshipWeb, { view: pipevine, selected: pipevine.focus, onchoose: () => {} });

		expect(container.querySelectorAll('line.animated').length).toBeGreaterThan(0);
	});
});

describe('RelationshipWeb when its web changes', () => {
	const VINE_NAME = "Plant: California Dutchman's pipe";
	const onchoose = vi.fn();
	let rerender: (props: { view: typeof battusWeb | typeof pipevine; selected: string }) => Promise<void>;

	const node = (name: string) => screen.getByRole('button', { name });
	const nextFrame = () => new Promise((done) => requestAnimationFrame(done));
	const x = (name: string) => Number(/translate\(([-\d.e]+) /.exec(node(name).getAttribute('transform') ?? '')?.[1]);

	beforeEach(() => {
		onchoose.mockClear();
		rerender = render(RelationshipWeb, { view: battusWeb, selected: battusWeb.focus, onchoose }).rerender;
	});

	it('moves the chosen node to the centre by steps, and keeps the keyboard on it', async () => {
		const start = x(VINE_NAME);
		node(VINE_NAME).focus();
		await rerender({ view: pipevine, selected: pipevine.focus });
		expect(x(VINE_NAME)).toBe(start);
		await waitFor(() => {
			expect(x(VINE_NAME)).toBeLessThan(start);
			expect(x(VINE_NAME)).toBeGreaterThan(320);
		});
		expect(document.activeElement).toBe(node(VINE_NAME));
		await waitFor(() => expect(x(VINE_NAME)).toBe(320));
		expect(screen.queryByRole('button', { name: /Raphanus/ })).toBeNull();
	});

	it('turns back from where it is', async () => {
		const start = x(VINE_NAME);
		await rerender({ view: pipevine, selected: pipevine.focus });
		// far enough from both ends for a jump to either to show
		await waitFor(() => expect(x(VINE_NAME)).toBeLessThan(start - 60));
		const there = x(VINE_NAME);
		await rerender({ view: battusWeb, selected: battusWeb.focus });
		await nextFrame();
		await nextFrame();
		expect(Math.abs(x(VINE_NAME) - there)).toBeLessThan(40);
		await waitFor(() => expect(x(VINE_NAME)).toBe(start));
	});

	it('leaves the keyboard alone when it is elsewhere', async () => {
		await rerender({ view: pipevine, selected: pipevine.focus });
		expect(document.activeElement).toBe(document.body);
	});

	it('hands over the node chosen', async () => {
		await fireEvent.click(node(VINE_NAME), { detail: 1 });
		expect(onchoose).toHaveBeenCalledExactlyOnceWith(pipevine.focus);
	});

	it('the second click of a double click is not a choice', async () => {
		await fireEvent.click(node(VINE_NAME), { detail: 2 });
		expect(onchoose).not.toHaveBeenCalled();
	});
});
