import { fireEvent, render, screen, within } from '@testing-library/svelte';
import { tick } from 'svelte';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { battusWeb } from '#lib/api/fixtures/battus-web.ts';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import { webs, type GraphAnswer, type RelationshipView } from '#lib/api/index.ts';
import Home from './Home.svelte';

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

const navigation = vi.hoisted(() => ({
	goto: vi.fn(async () => {}),
	/** What the screen asked to be told before the visitor leaves for another address. */
	leaving: [] as (() => void)[]
}));
vi.mock('$app/navigation', () => ({
	goto: navigation.goto,
	beforeNavigate: (callback: () => void) => navigation.leaving.push(callback)
}));

const address = vi.hoisted(() => ({ page: { url: new URL('http://localhost/app/') } }));
vi.mock('$app/state', () => address);

const VINE = 'plants/aristolochia-californica';
const ACID = 'chemistry/aristolochic-acid-i';
const RADISH = 'plants/raphanus-sativus';
const VINE_NAME = "Plant: California Dutchman's pipe";
const ACID_NAME = 'Compound: Aristolochic Acid I';
const RADISH_NAME = 'Plant: Raphanus sativus';

const node = (name: string) => screen.getByRole('button', { name });
const pressed = (name: string) => node(name).getAttribute('aria-pressed') === 'true';
const card = () => within(screen.getByRole('article')).getByRole('heading', { level: 2 }).textContent;
const status = () => screen.getByRole('status').textContent?.trim();

describe('Choosing a circle', () => {
	/** The webs asked for, in order, each answered when the test says so. */
	let asked: { focus: string | undefined; answer: (with_: GraphAnswer) => Promise<void> }[];

	const answerTo = async (focus: string, answer: GraphAnswer) => {
		const ask = asked.find((a) => a.focus === focus);
		if (!ask) throw new Error(`${focus} was not asked for`);
		await ask.answer(answer);
	};

	beforeEach(() => {
		vi.restoreAllMocks();
		navigation.goto.mockClear();
		navigation.leaving.length = 0;
		address.page.url = new URL('http://localhost/app/');
		asked = [];
		vi.spyOn(webs, 'around').mockImplementation(
			(focus) =>
				new Promise((resolve) => {
					asked.push({
						focus,
						answer: async (answer) => {
							resolve(answer);
							await new Promise((done) => setTimeout(done));
							await tick();
						}
					});
				})
		);
	});

	it('rings the node at once, and moves the address when its web is there', async () => {
		render(Home, { view: battusWeb });

		await fireEvent.click(node(VINE_NAME));
		expect(pressed(VINE_NAME)).toBe(true);
		expect(card()).toBe('Pipevine Swallowtail');
		expect(navigation.goto).not.toHaveBeenCalled();

		await answerTo(VINE, { kind: 'view', view: pipevine });
		expect(navigation.goto).toHaveBeenCalledExactlyOnceWith('/app/?focus=plants%2Faristolochia-californica', {
			reset: false,
			replace: false,
			refreshAll: false
		});
	});

	it('only the last chosen moves', async () => {
		render(Home, { view: battusWeb });

		await fireEvent.click(node(VINE_NAME));
		await fireEvent.keyDown(node(ACID_NAME), { key: 'Enter' });
		await answerTo(VINE, { kind: 'view', view: pipevine });

		expect(navigation.goto).not.toHaveBeenCalled();
		expect(pressed(ACID_NAME)).toBe(true);
		expect(asked.map((a) => a.focus)).toEqual([VINE, ACID]);
	});

	it('the circle already being fetched is not asked for again', async () => {
		render(Home, { view: battusWeb });

		await fireEvent.click(node(VINE_NAME));
		await fireEvent.click(node(VINE_NAME));

		expect(asked).toHaveLength(1);
	});

	it('a circle chosen, left and chosen again moves once', async () => {
		const answer = Promise.resolve<GraphAnswer>({ kind: 'view', view: pipevine });
		vi.mocked(webs.around).mockImplementation((focus) => (focus === VINE ? answer : new Promise(() => {})));
		render(Home, { view: battusWeb });

		// three choices before any answer can arrive
		node(VINE_NAME).dispatchEvent(new MouseEvent('click', { bubbles: true }));
		node(ACID_NAME).dispatchEvent(new MouseEvent('click', { bubbles: true }));
		node(VINE_NAME).dispatchEvent(new MouseEvent('click', { bubbles: true }));
		await new Promise((done) => setTimeout(done));

		expect(navigation.goto).toHaveBeenCalledOnce();
	});

	it('the centre calls off the circle being fetched', async () => {
		render(Home, { view: battusWeb });

		await fireEvent.click(node(VINE_NAME));
		await fireEvent.click(node('Insect: Pipevine Swallowtail'));
		await answerTo(VINE, { kind: 'view', view: pipevine });

		expect(navigation.goto).not.toHaveBeenCalled();
		expect(pressed('Insect: Pipevine Swallowtail')).toBe(true);
	});

	it('a navigation begun meanwhile wins', async () => {
		render(Home, { view: battusWeb });

		await fireEvent.click(node(VINE_NAME));
		navigation.leaving.forEach((callback) => callback());
		await answerTo(VINE, { kind: 'view', view: pipevine });

		expect(navigation.goto).not.toHaveBeenCalled();
	});

	it('the address already shown is replaced', async () => {
		address.page.url = new URL('http://localhost/app/?focus=plants%2Faristolochia-californica');
		render(Home, { view: battusWeb, missed: VINE });

		await fireEvent.click(node(VINE_NAME));
		await answerTo(VINE, { kind: 'view', view: pipevine });

		expect(navigation.goto).toHaveBeenCalledExactlyOnceWith('/app/?focus=plants%2Faristolochia-californica', {
			reset: false,
			replace: true,
			refreshAll: true
		});
	});

	it('stays, shows the node, and can be asked again', async () => {
		render(Home, { view: battusWeb });

		await fireEvent.click(node(VINE_NAME));
		await answerTo(VINE, { kind: 'failed' });

		expect(card()).toBe("California Dutchman's pipe");
		expect(navigation.goto).not.toHaveBeenCalled();
		expect(status()).toBe(
			"The web around California Dutchman's pipe could not be drawn just now. You are still at Pipevine Swallowtail."
		);
		expect(screen.getByRole('status').classList.contains('hidden')).toBe(false);

		await fireEvent.click(node(VINE_NAME));
		expect(asked.map((a) => a.focus)).toEqual([VINE, VINE]);
	});

	it('a node that cannot be a focus only shows its card', async () => {
		const view: RelationshipView = {
			...battusWeb,
			nodes: battusWeb.nodes.map((n) => (n.id === RADISH ? { ...n, focusable: false } : n))
		};
		render(Home, { view });

		await fireEvent.click(node(RADISH_NAME));

		expect(webs.around).not.toHaveBeenCalled();
		expect(card()).toBe('Raphanus sativus');
		expect(status()).toBe('Showing Raphanus sativus.');
		expect(screen.getByRole('status').classList.contains('hidden')).toBe(true);
		expect(screen.getByText('This one has no web of its own.')).toBeTruthy();
	});
});
