import { fireEvent, render, screen, within } from '@testing-library/svelte';
import { tick } from 'svelte';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { battusWeb } from '#lib/api/fixtures/battus-web.ts';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import { webs, type GraphAnswer, type RelationshipView } from '#lib/api/index.ts';
import { reading } from '#lib/reading.svelte.ts';
import Page from './+page.svelte';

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

const address = vi.hoisted(() => ({ page: { url: new URL('http://localhost/app/'), state: {} } }));
vi.mock('$app/state', () => address);

const VINE = 'plants/aristolochia-californica';
const CENTRED = "California Dutchman's pipe is now in the centre.";

const card = () => within(screen.getByRole('article')).getByRole('heading', { level: 2 }).textContent;
const status = () => screen.getByRole('status').textContent?.trim();

/** What `load` hands the page. */
const asked = (focus: string | undefined, graph: GraphAnswer | Promise<GraphAnswer>) => ({
	params: {},
	data: { focus, graph: Promise.resolve(graph) }
});
const found = (view: RelationshipView): GraphAnswer => ({ kind: 'view', view });

async function settle() {
	await new Promise((done) => setTimeout(done));
	await tick();
}

async function openOnBattus() {
	const { rerender, container } = render(Page, asked(undefined, found(battusWeb)));
	await settle();
	return {
		svg: () => container.querySelector('svg.web'),
		go: async (props: ReturnType<typeof asked>) => {
			await rerender(props);
			await settle();
		}
	};
}

describe('The home page', () => {
	afterEach(() => {
		reading.depth = 'elementary';
		address.page.state = {};
	});

	it('keeps the svg and the reading depth when the web changes', async () => {
		const { svg, go } = await openOnBattus();
		const before = svg();
		reading.depth = 'university';

		await go(asked(VINE, found(pipevine)));

		expect(before).not.toBeNull();
		expect(svg()).toBe(before);
		expect(screen.getByText(pipevine.nodes[0]?.description?.university ?? 'no description')).toBeTruthy();
		expect(card()).toBe("California Dutchman's pipe");
		expect(status()).toBe(CENTRED);
	});

	it('keeps the current web while the next is fetched', async () => {
		const { go } = await openOnBattus();

		await go(asked(VINE, new Promise(() => {})));

		expect(card()).toBe('Pipevine Swallowtail');
	});

	it('keeps the current web when the next cannot be had', async () => {
		const { go } = await openOnBattus();

		await go(asked('plants/raphanus-sativus', { kind: 'failed' }));

		expect(status()).toBe(
			'The web around Raphanus sativus could not be drawn just now. You are still at Pipevine Swallowtail.'
		);
		expect(card()).toBe('Raphanus sativus');
	});

	it('says so for a web it does not hold', async () => {
		const { go } = await openOnBattus();

		await go(asked('insects/apis-mellifera', { kind: 'failed' }));

		expect(status()).toBe('That web could not be drawn just now. You are still at Pipevine Swallowtail.');
		expect(card()).toBe('Pipevine Swallowtail');
	});

	it('says so for the featured web too', async () => {
		const { go } = await openOnBattus();

		await go(asked(undefined, { kind: 'failed' }));

		expect(status()).toBe('That web could not be drawn just now. You are still at Pipevine Swallowtail.');
	});

	it('a web that arrives after all ends the failure', async () => {
		const { go } = await openOnBattus();
		vi.spyOn(webs, 'around').mockResolvedValueOnce({ kind: 'failed' });
		await fireEvent.click(screen.getByRole('button', { name: "Plant: California Dutchman's pipe" }));
		await settle();
		expect(status()).toMatch(/could not be drawn just now/);

		await go(asked(VINE, found(pipevine)));

		expect(status()).toBe(CENTRED);
		expect(screen.getByRole('status').classList.contains('hidden')).toBe(true);
	});

	it('starts again when the web on the screen is asked for again', async () => {
		const { svg, go } = await openOnBattus();
		const before = svg();
		vi.spyOn(webs, 'around').mockResolvedValueOnce({ kind: 'failed' });
		await fireEvent.click(screen.getByRole('button', { name: "Plant: California Dutchman's pipe" }));
		await settle();

		await go(asked(undefined, found(battusWeb)));

		expect(card()).toBe('Pipevine Swallowtail');
		expect(status()).toBe('Pipevine Swallowtail is now in the centre.');
		expect(svg()).toBe(before);
	});

	it('keeps the trail of the web on the screen while the next is fetched, or cannot be had', async () => {
		const stops = () => screen.queryByRole('navigation', { name: 'Your trail' })?.querySelectorAll('a').length ?? 0;
		const { go } = await openOnBattus();
		address.page.state = { trail: [{ id: 'insects/battus-philenor', label: 'Pipevine Swallowtail' }] };
		await go(asked(VINE, found(pipevine)));
		expect(stops()).toBe(1);

		address.page.state = {};
		await go(asked('insects/apis-mellifera', new Promise(() => {})));
		expect(stops()).toBe(1);
		await go(asked('insects/apis-mellifera', { kind: 'failed' }));
		expect(stops()).toBe(1);

		await go(asked(undefined, found(battusWeb)));
		expect(stops()).toBe(0);
	});

	it('drops an answer that comes too late', async () => {
		const { go } = await openOnBattus();
		let answerLate: (answer: GraphAnswer) => void = () => {};
		await go(asked('plants/raphanus-sativus', new Promise((resolve) => (answerLate = resolve))));
		await go(asked(VINE, found(pipevine)));

		answerLate({ kind: 'failed' });
		await settle();

		expect(card()).toBe("California Dutchman's pipe");
		expect(status()).toBe(CENTRED);
	});

	it.each([
		{ kind: 'not-found', says: /Nothing in the catalog goes by that name/ },
		{ kind: 'failed', says: /The web could not be drawn just now/ }
	] as const)('with no web yet, says what $kind means, then draws the one asked for next', async ({ kind, says }) => {
		const { rerender } = render(Page, asked('plants/nothing', { kind }));
		expect(screen.getByText('Drawing the web…')).toBeTruthy();
		await settle();
		expect(screen.getByText(says)).toBeTruthy();

		await rerender(asked(undefined, found(battusWeb)));
		await settle();

		expect(screen.queryByText(says)).toBeNull();
		expect(card()).toBe('Pipevine Swallowtail');
	});
});
