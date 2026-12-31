import { fireEvent, render, screen, within } from '@testing-library/svelte';
import { tick } from 'svelte';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { battusWeb } from '#lib/api/fixtures/battus-web.ts';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import { webs, type GraphAnswer } from '#lib/api/index.ts';
import { awaitArrival } from '#lib/arrival.ts';
import type { Stop } from '#lib/trail.ts';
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
	goto: vi.fn<(url: string, options: { state?: { trail?: unknown } }) => Promise<void>>(async () => {})
}));
vi.mock('$app/navigation', () => ({ goto: navigation.goto, beforeNavigate: () => {} }));
const address = vi.hoisted(() => ({ page: { url: new URL('http://localhost/app/'), state: {} } }));
vi.mock('$app/state', () => address);

const SWALLOWTAIL: Stop = { id: 'insects/battus-philenor', label: 'Pipevine Swallowtail' };
const VINE: Stop = { id: 'plants/aristolochia-californica', label: "California Dutchman's pipe" };
const ACID: Stop = { id: 'chemistry/aristolochic-acid-i', label: 'Aristolochic Acid I' };
const loop = [SWALLOWTAIL, VINE, ACID];

const heading = () => within(screen.getByRole('article')).getByRole('heading', { level: 2 });
const trailLink = (name: string) => within(screen.getByRole('navigation', { name: 'Your trail' })).getByRole('link', { name });
async function settle() {
	await new Promise((done) => setTimeout(done));
	await tick();
}

describe('A journey through Explore', () => {
	const scrolled = vi.fn();

	beforeEach(() => {
		navigation.goto.mockClear();
		scrolled.mockClear();
		address.page.url = new URL('http://localhost/app/');
		Element.prototype.scrollIntoView = scrolled;
		vi.spyOn(webs, 'around').mockImplementation(
			async (focus): Promise<GraphAnswer> => ({ kind: 'view', view: focus === VINE.id ? pipevine : battusWeb })
		);
	});
	afterEach(() => vi.restoreAllMocks());

	it('passes the trail on with a question', async () => {
		render(Home, { view: battusWeb, trail: [ACID] });

		await fireEvent.click(screen.getByRole('link', { name: 'What do its young eat?' }));
		await settle();

		expect(navigation.goto).toHaveBeenCalledExactlyOnceWith('/app/?focus=plants%2Faristolochia-californica', {
			reset: false,
			replace: false,
			refreshAll: false,
			state: { trail: [ACID, SWALLOWTAIL] },
			persistState: true
		});
	});

	it('an earlier stop cuts the trail there', async () => {
		render(Home, { view: battusWeb, trail: loop });

		await fireEvent.click(trailLink(VINE.label));
		await settle();

		expect(navigation.goto).toHaveBeenCalledOnce();
		expect(navigation.goto.mock.calls[0]?.[0]).toBe('/app/?focus=plants%2Faristolochia-californica');
		expect(navigation.goto.mock.calls[0]?.[1].state).toEqual({ trail: [SWALLOWTAIL] });
	});

	it('an earlier stop at the same organism is a step too', async () => {
		address.page.url = new URL('http://localhost/app/?focus=insects%2Fbattus-philenor');
		render(Home, { view: battusWeb, trail: loop });

		await fireEvent.click(trailLink(SWALLOWTAIL.label));
		await settle();

		expect(navigation.goto).toHaveBeenCalledExactlyOnceWith('/app/?focus=insects%2Fbattus-philenor', {
			reset: false,
			replace: false,
			refreshAll: false,
			state: { trail: [] },
			persistState: true
		});
	});

	it('a stop whose web cannot be had is named, and the card stays', async () => {
		vi.mocked(webs.around).mockResolvedValue({ kind: 'failed' });
		render(Home, { view: pipevine, trail: [{ id: 'plants/far-away', label: 'Far away' }] });

		await fireEvent.click(trailLink('Far away'));
		await settle();

		const says = "The web around Far away could not be drawn just now. You are still at California Dutchman's pipe.";
		expect(screen.getByRole('status').textContent.trim()).toBe(says);
		expect(within(screen.getByRole('navigation', { name: 'Your trail' })).getByText(says)).toBeTruthy();
		expect(heading().textContent).toBe(VINE.label);
		expect(navigation.goto).not.toHaveBeenCalled();
	});

	it('never names a stop reached earlier when the address cannot be had', async () => {
		const { rerender } = render(Home, { view: battusWeb, trail: [{ id: VINE.id, label: 'Earlier stop' }] });
		await fireEvent.click(trailLink('Earlier stop'));
		await settle();
		await rerender({ view: pipevine, trail: [] });

		await rerender({ view: pipevine, trail: [], missed: 'insects/apis-mellifera' });

		expect(screen.getByRole('status').textContent.trim()).toBe(
			"That web could not be drawn just now. You are still at California Dutchman's pipe."
		);
	});

	it('says above the card that the address, or the thread of a card, could not be had', async () => {
		const told = () => document.querySelector('.told')?.textContent;
		const says = "The web around California Dutchman's pipe could not be drawn just now. You are still at Pipevine Swallowtail.";
		vi.mocked(webs.around).mockResolvedValue({ kind: 'failed' });
		const { rerender } = render(Home, { view: battusWeb, missed: VINE.id });
		expect(told()).toBe(says);

		await fireEvent.click(screen.getByRole('link', { name: 'Follow this thread' }));
		await settle();
		expect(told()).toBe(says);
		expect(heading().textContent).toBe(VINE.label);

		await rerender({ view: { ...battusWeb }, missed: undefined });
		expect(told()).toBeUndefined();
	});

	it('the card says how you got here, before it describes the organism', () => {
		render(Home, { view: battusWeb, trail: loop });

		const card = within(screen.getByRole('article'));
		const how = card.getByRole('heading', { level: 3 });
		expect(how.textContent).toBe('Pipevine Swallowtail stores as armour Aristolochic Acid I');
		const armour = battusWeb.links.find((link) => link.label === 'stores as armour')?.why.elementary ?? '';
		const about = battusWeb.nodes[0]?.description?.elementary ?? '';
		expect(card.getByText(armour)).toBeTruthy();
		expect(how.compareDocumentPosition(card.getByText(about))).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
	});

	it('the card says nothing of a last stop it is not linked to', () => {
		render(Home, { view: battusWeb, trail: [{ id: 'plants/far-away', label: 'Far away' }] });

		expect(within(screen.getByRole('article')).queryByRole('heading', { level: 3 })).toBeNull();
	});

	it('a question brings the reader to the heading of the next card', async () => {
		const { rerender } = render(Home, { view: battusWeb });
		await fireEvent.click(screen.getByRole('link', { name: 'What do its young eat?' }));
		await settle();
		expect(document.activeElement).not.toBe(heading());

		await rerender({ view: pipevine, trail: [SWALLOWTAIL] });
		await settle();

		expect(document.activeElement).toBe(heading());
		expect(heading().textContent).toBe(VINE.label);
		expect(scrolled).toHaveBeenCalledOnce();
	});

	it('a question on another page does too, once', async () => {
		awaitArrival(VINE.id);
		const { unmount } = render(Home, { view: pipevine, trail: [SWALLOWTAIL] });
		await settle();
		expect(document.activeElement).toBe(heading());
		unmount();

		render(Home, { view: pipevine, trail: [SWALLOWTAIL] });
		await settle();

		expect(document.activeElement).toBe(document.body);
	});

	it('a circle keeps the reader in the web', async () => {
		const { rerender } = render(Home, { view: battusWeb });
		const circle = screen.getByRole('button', { name: `Plant: ${VINE.label}` });
		circle.focus();
		await fireEvent.click(circle);
		await settle();

		await rerender({ view: pipevine, trail: [SWALLOWTAIL] });
		await settle();

		expect(document.activeElement).toBe(screen.getByRole('button', { name: `Plant: ${VINE.label}` }));
		expect(scrolled).not.toHaveBeenCalled();
	});

	it('another web than the one asked for does not take the focus', async () => {
		const { rerender } = render(Home, { view: battusWeb });
		await fireEvent.click(screen.getByRole('link', { name: 'What do its young eat?' }));
		await settle();

		await rerender({ view: { ...battusWeb } });
		await settle();
		await rerender({ view: pipevine });
		await settle();

		expect(document.activeElement).not.toBe(heading());
	});

	it('takes the trail along to the species card', async () => {
		render(Home, { view: battusWeb, trail: loop });

		await fireEvent.click(screen.getByRole('link', { name: 'Open the card' }));

		expect(navigation.goto).toHaveBeenCalledExactlyOnceWith('/app/insects/battus-philenor', {
			state: { trail: loop },
			persistState: true
		});
	});
});
