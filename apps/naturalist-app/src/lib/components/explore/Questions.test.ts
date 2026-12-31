import { createEvent, fireEvent, render, screen, within } from '@testing-library/svelte';
import { describe, expect, it, vi } from 'vitest';
import { battusWeb } from '#lib/api/fixtures/battus-web.ts';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import { nodeOf, pipevineWithUnknown } from '#lib/api/fixtures/variants.ts';
import type { RelationshipView } from '#lib/api/index.ts';
import Questions from './Questions.svelte';

const VINE = 'plants/aristolochia-californica';
const YOUNG = 'What do its young eat?';
const NECTAR = 'Where does it drink nectar?';
const ARMOUR = 'How does it protect itself?';

const next = () => within(screen.getByRole('region', { name: 'Where to next?' }));
const asked = () => next().getAllByRole('heading', { level: 3 }).map((heading) => heading.textContent.trim());
const show = (view: RelationshipView, more = {}) => {
	const onfollow = vi.fn();
	return { onfollow, ...render(Questions, { view, depth: 'elementary', onfollow, ...more }) };
};
/** `view` with one of its nodes changed. */
const changed = (view: RelationshipView, id: string, change: Partial<RelationshipView['nodes'][number]>) => ({
	...view,
	nodes: view.nodes.map((node) => (node.id === id ? { ...node, ...change } : node))
});
const alone = (view: RelationshipView, change: Partial<RelationshipView['nodes'][number]> = {}): RelationshipView => ({
	complete: true,
	focus: view.focus,
	nodes: [{ ...nodeOf(view, view.focus), ...change }],
	links: [],
	questions: []
});

describe('Questions', () => {
	it('draws the questions in the order given, at the level', async () => {
		const { rerender } = show(battusWeb);
		expect(asked()).toEqual([YOUNG, NECTAR, ARMOUR]);

		await rerender({ depth: 'university' });

		expect(asked()).toEqual([
			'What are its larval host plants?',
			'What are its adult nectar sources?',
			'Which defensive compounds does it sequester?'
		]);
	});

	it('goes straight to the one answer', async () => {
		const { onfollow } = show(battusWeb);
		const link = next().getByRole('link', { name: YOUNG });
		expect(link.getAttribute('href')).toBe('/app/?focus=plants%2Faristolochia-californica');
		expect(link.getAttribute('data-sveltekit-preload-data')).toBe('false');

		await fireEvent.click(link);

		expect(onfollow).toHaveBeenCalledExactlyOnceWith(VINE);
	});

	it('opens a list of several answers in place, in the order given, and closes it', async () => {
		show(battusWeb);
		const button = next().getByRole('button', { name: NECTAR });
		expect(button.getAttribute('aria-expanded')).toBe('false');
		expect(next().queryAllByRole('listitem')).toHaveLength(0);

		await fireEvent.click(button);

		expect(button.getAttribute('aria-expanded')).toBe('true');
		expect(document.getElementById(button.getAttribute('aria-controls') ?? '')).not.toBeNull();
		expect(next().getAllByRole('listitem')).toHaveLength(6);
		expect(next().getAllByRole('link').slice(1).map((link) => link.textContent.trim())).toEqual([
			'Raphanus sativus',
			'Aesculus californica',
			'Centaurea solstitialis',
			'Dichelostemma capitatum',
			'Eriodictyon californicum',
			'Triteleia laxa'
		]);
		const why = battusWeb.questions[1]?.why?.elementary ?? 'the fixture lost its reason';
		expect(next().getAllByText(why)).toHaveLength(1);
		expect(within(next().getAllByRole('listitem')[0] as HTMLElement).queryByText('Not catalogued yet')).toBeNull();
		expect(within(next().getAllByRole('listitem')[1] as HTMLElement).getByText('Not catalogued yet')).toBeTruthy();

		await fireEvent.click(button);
		expect(next().queryAllByRole('listitem')).toHaveLength(0);
	});

	it('gives each answer its own reason, and says who a link is inherited from', async () => {
		show(pipevineWithUnknown);

		await fireEvent.click(next().getByRole('button', { name: 'Whose young eat it?' }));

		const [battus, papilio] = next().getAllByRole('listitem') as [HTMLElement, HTMLElement];
		const eats = pipevine.questions.find((question) => question.key === 'larva-eats-to');
		expect(within(battus).getByText(eats?.why?.elementary ?? 'the fixture lost its reason')).toBeTruthy();
		expect(battus.querySelector('img')?.getAttribute('src')).toBe(
			`/photos/${nodeOf(pipevine, 'insects/battus-philenor').photo}/tile`
		);
		expect(within(papilio).getByText('Inherited from Papilionidae.')).toBeTruthy();
	});

	it('opens the console page of an answer that cannot be a centre', async () => {
		const url = '/insects/families/syrphidae';
		const { onfollow } = show(changed(battusWeb, VINE, { focusable: false, url }));

		await fireEvent.click(next().getByRole('button', { name: YOUNG }));
		const link = next().getByRole('link', { name: "California Dutchman's pipe (opens the console)" });
		expect(link.getAttribute('href')).toBe(url);
		expect(link.getAttribute('rel')).toBe('external');
		const click = createEvent.click(link);
		// jsdom cannot leave the page, so the test does it
		link.addEventListener('click', (event) => event.preventDefault());
		await fireEvent(link, click);

		expect(onfollow).not.toHaveBeenCalled();
	});

	it('names an answer with no page to open', async () => {
		show(changed(battusWeb, VINE, { focusable: false, url: null }));

		await fireEvent.click(next().getByRole('button', { name: YOUNG }));

		expect(next().getByText("California Dutchman's pipe")).toBeTruthy();
		expect(next().queryByRole('link', { name: /Dutchman/ })).toBeNull();
	});

	it('invites a watch where nothing is linked yet', () => {
		show(alone(battusWeb));

		expect(next().getByText('This one is not explored yet.')).toBeTruthy();
		expect(
			next().getByText('Watch one for a while. What does it eat, and who visits it?')
		).toBeTruthy();
	});

	it('invites no watch of what cannot be seen outdoors', () => {
		show(alone(battusWeb, { sightingUrl: null }));

		expect(next().getByText('This one is not explored yet.')).toBeTruthy();
		expect(next().queryByText(/Watch one/)).toBeNull();
	});

	const MISSING = 'Some of what we know about it could not be loaded just now. Try again in a moment.';

	it('never calls an entry unexplored when its links could not be had', () => {
		show({ ...alone(battusWeb), complete: false });

		expect(next().getByText(MISSING)).toBeTruthy();
		expect(next().queryByText(/not explored yet/)).toBeNull();
		expect(next().queryByText(/Watch one/)).toBeNull();
	});

	it('says "Not catalogued yet" of an answer only when every domain answered', async () => {
		const { rerender } = show(battusWeb);
		await fireEvent.click(next().getByRole('button', { name: NECTAR }));
		expect(next().getAllByText('Not catalogued yet').length).toBeGreaterThan(0);

		await rerender({ view: { ...battusWeb, complete: false } });
		expect(next().getAllByRole('listitem')).toHaveLength(6);
		expect(next().queryByText('Not catalogued yet')).toBeNull();
	});

	it('says nothing is missing when the server does not say', () => {
		show({ ...battusWeb, complete: undefined as unknown as boolean });

		expect(next().queryByText(MISSING)).toBeNull();
	});

	it('draws the questions it has, and says that there may be more', async () => {
		const { rerender } = show({ ...battusWeb, complete: false });
		expect(asked()).toEqual([YOUNG, NECTAR, ARMOUR]);
		expect(next().getByText(MISSING)).toBeTruthy();

		await rerender({ view: battusWeb });
		expect(next().queryByText(MISSING)).toBeNull();
	});

	it('follows a double click once, and never lets the browser take it', async () => {
		const { onfollow } = show(battusWeb);
		const link = next().getByRole('link', { name: YOUNG });
		const second = createEvent.click(link, { detail: 2 });

		await fireEvent.click(link, { detail: 1 });
		await fireEvent(link, second);

		expect(onfollow).toHaveBeenCalledOnce();
		expect(second.defaultPrevented).toBe(true);
	});

	it.each(['ctrlKey', 'metaKey', 'shiftKey', 'altKey'])('leaves a click with %s to the browser', async (key) => {
		const { onfollow } = show(battusWeb);
		const link = next().getByRole('link', { name: YOUNG });
		const click = createEvent.click(link, { [key]: true });
		let taken = true;
		document.addEventListener(
			'click',
			(event) => {
				taken = event.defaultPrevented;
				event.preventDefault();
			},
			{ once: true }
		);

		await fireEvent(link, click);

		expect(onfollow).not.toHaveBeenCalled();
		expect(taken).toBe(false);
	});

	it('closes an opened list when the centre changes, and not for the same centre', async () => {
		const { rerender } = show(battusWeb);
		await fireEvent.click(next().getByRole('button', { name: NECTAR }));

		await rerender({ view: { ...battusWeb } });
		expect(next().getByRole('button', { name: NECTAR }).getAttribute('aria-expanded')).toBe('true');

		await rerender({ view: pipevine });
		await rerender({ view: battusWeb });
		expect(next().getByRole('button', { name: NECTAR }).getAttribute('aria-expanded')).toBe('false');
	});

	it('says a refusal at the question that was asked', async () => {
		const { rerender } = show(battusWeb);
		await fireEvent.click(next().getByRole('link', { name: YOUNG }));

		await rerender({ refused: { id: VINE, says: 'It could not be drawn just now.' } });

		const card = next().getByRole('link', { name: YOUNG }).closest('.card') as HTMLElement;
		expect(within(card).getByText('It could not be drawn just now.')).toBeTruthy();
		expect(next().getAllByText('It could not be drawn just now.')).toHaveLength(1);
	});
});
