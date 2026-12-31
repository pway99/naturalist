import { fireEvent, render, screen, within } from '@testing-library/svelte';
import { tick } from 'svelte';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { battus } from '#lib/api/fixtures/battus.ts';
import { battusWeb } from '#lib/api/fixtures/battus-web.ts';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import { takeArrival } from '#lib/arrival.ts';
import { webs, type GraphAnswer, type InsectSpeciesView } from '#lib/api/index.ts';
import { reading } from '#lib/reading.svelte.ts';
import SpeciesCard from './SpeciesCard.svelte';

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

function variant(change: Partial<InsectSpeciesView>): InsectSpeciesView {
	return { ...battus, ...change };
}

const goto = vi.hoisted(() => vi.fn(async () => {}));
vi.mock('$app/navigation', () => ({ goto, beforeNavigate: () => {} }));
const address = vi.hoisted(() => ({ page: { url: new URL('http://localhost/app/insects/battus-philenor'), state: {} } }));
vi.mock('$app/state', () => address);

beforeEach(() => {
	goto.mockClear();
	address.page.state = {};
	vi.spyOn(webs, 'around').mockResolvedValue({ kind: 'failed' });
});
afterEach(() => {
	reading.depth = 'elementary';
	vi.restoreAllMocks();
});

describe('SpeciesCard', () => {
	it('names the species and shows where it sits in the tree, from its own clade', () => {
		const { container } = render(SpeciesCard, { card: battus });

		expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Pipevine Swallowtail');
		expect(container.querySelector('.box.current')?.textContent).toContain('Troidini');
	});

	it('opens with the species, and says where it sits after that', () => {
		render(SpeciesCard, { card: battus });

		const name = screen.getByRole('heading', { level: 1 });
		const place = screen.getByRole('heading', { name: 'Where it sits in the tree of life' });
		expect(name.compareDocumentPosition(place) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
	});

	it('leaves no empty column when nothing is known beside its stages', () => {
		const bare = variant({ nectarSources: [], fieldMarks: [], broods: null });
		const { container, unmount } = render(SpeciesCard, { card: battus });
		expect(container.querySelectorAll('.facts > section').length).toBe(3);
		unmount();

		render(SpeciesCard, { card: bare });
		expect(screen.getByRole('region', { name: 'Armour at every stage' })).toBeTruthy();
		expect(document.querySelector('.facts')).toBeNull();
	});

	it('walks its ranks, and leads from Class Insecta back to the orders', async () => {
		render(SpeciesCard, { card: battus });

		await fireEvent.click(screen.getByRole('radio', { name: 'Linnaean ranks' }));
		const ranks = within(screen.getByRole('list', { name: 'Linnaean ranks' }));
		expect(ranks.getByText('Battus philenor')).toBeTruthy();
		expect(ranks.getByRole('link', { name: 'Insecta' }).getAttribute('href')).toBe('/app/insects');
	});

	it('shows its kind and role, and says nothing of a collection to an anonymous viewer', () => {
		render(SpeciesCard, { card: battus });

		expect(screen.getByText('Insect')).toBeTruthy();
		expect(screen.getByText('Keystone')).toBeTruthy();
		expect(screen.getByText('Beneficial')).toBeTruthy();
		expect(screen.queryByText('In your collection')).toBeNull();
	});

	it('tells a collector the species is in their collection', () => {
		render(SpeciesCard, { card: variant({ viewer: { signedIn: true, collected: true } }) });

		expect(screen.getByText('In your collection')).toBeTruthy();
	});

	it('reads the description at the depth chosen', async () => {
		render(SpeciesCard, { card: battus });

		expect(screen.getByText(battus.description.elementary)).toBeTruthy();
		reading.depth = 'preschool';
		await tick();
		expect(screen.getByText(battus.description.preschool)).toBeTruthy();
	});

	it('connects back to the web, centred on the species', () => {
		render(SpeciesCard, { card: battus });

		expect(screen.getByRole('link', { name: 'See how it connects' }).getAttribute('href')).toBe(
			'/app/?focus=insects%2Fbattus-philenor'
		);
	});

	it('lists where the adults drink, each a thread into the web', () => {
		render(SpeciesCard, { card: battus });

		const radish = screen.getByRole('link', { name: 'Raphanus sativus' });
		expect(radish.getAttribute('href')).toBe('/app/?focus=plants%2Fraphanus-sativus');
		expect(screen.getAllByRole('listitem').length).toBeGreaterThan(battus.nectarSources.length);
	});

	it('shows the field marks and the broods', () => {
		render(SpeciesCard, { card: battus });

		expect(screen.getByText('scaled wings')).toBeTruthy();
		expect(screen.getByRole('heading', { name: 'Broods: indeterminate' })).toBeTruthy();
	});
});

describe('The questions on the species card', () => {
	const SPECIES = { id: 'insects/battus-philenor', label: 'Pipevine Swallowtail' };
	const VINE = 'plants/aristolochia-californica';
	const before = { id: 'chemistry/aristolochic-acid-i', label: 'Aristolochic Acid I' };
	const young = () => screen.getByRole('link', { name: 'What do its young eat?' });
	const settle = async () => {
		await new Promise((done) => setTimeout(done));
		await tick();
	};
	const answer = (answers: Record<string, GraphAnswer>) =>
		vi.mocked(webs.around).mockImplementation(async (focus) => answers[focus ?? ''] ?? { kind: 'failed' });
	const found = { [SPECIES.id]: { kind: 'view', view: battusWeb } } as const;

	it('are the ones Explore asks, after the description, with a sighting to record', async () => {
		answer(found);
		render(SpeciesCard, { card: battus });
		await settle();

		const next = screen.getByRole('region', { name: 'Where to next?' });
		expect(within(next).getAllByRole('heading', { level: 3 }).map((h) => h.textContent.trim())).toEqual(
			battusWeb.questions.map((question) => question.words.elementary)
		);
		expect(screen.getByText(battus.description.elementary).compareDocumentPosition(next)).toBe(
			Node.DOCUMENT_POSITION_FOLLOWING
		);
		expect(screen.getByRole('link', { name: /Record a sighting/ }).getAttribute('href')).toBe(
			battusWeb.nodes[0]?.sightingUrl
		);
	});

	it('open Explore at the answer, with this species as the last stop', async () => {
		answer({ ...found, [VINE]: { kind: 'view', view: pipevine } });
		address.page.state = { trail: [before] };
		render(SpeciesCard, { card: battus });
		await settle();

		await fireEvent.click(young());
		await settle();

		expect(goto).toHaveBeenCalledExactlyOnceWith('/app/?focus=plants%2Faristolochia-californica', {
			reset: false,
			state: { trail: [before, SPECIES] },
			persistState: true
		});
		// Explore starts the reader at the answer's card
		expect(takeArrival()).toBe(VINE);
	});

	it('stay, and say so, when the answer cannot be had', async () => {
		answer(found);
		render(SpeciesCard, { card: battus });
		await settle();

		await fireEvent.click(young());
		await settle();

		const says =
			"The web around California Dutchman's pipe could not be drawn just now. You are still at Pipevine Swallowtail.";
		expect(within(young().closest('.card') as HTMLElement).getByText(says)).toBeTruthy();
		expect(screen.getByRole('status').textContent.trim()).toBe(says);
		expect(goto).not.toHaveBeenCalled();
		await fireEvent.click(young());
		expect(vi.mocked(webs.around).mock.calls.map(([focus]) => focus)).toEqual([SPECIES.id, VINE, VINE]);
	});

	it('are all that is missing when the web cannot be had', async () => {
		render(SpeciesCard, { card: battus });
		await settle();

		expect(screen.queryByText('Where to next?')).toBeNull();
		expect(screen.queryByText('Have you seen one?')).toBeNull();
		expect(screen.getByRole('heading', { name: 'Field marks' })).toBeTruthy();
		expect(screen.getByRole('link', { name: 'See how it connects' })).toBeTruthy();
	});

	it('of the last species never show on the next', async () => {
		let late: (answer: GraphAnswer) => void = () => {};
		vi.mocked(webs.around).mockImplementation((focus) =>
			focus === SPECIES.id ? new Promise((resolve) => (late = resolve)) : Promise.resolve({ kind: 'failed' })
		);
		const { rerender } = render(SpeciesCard, { card: battus });

		await rerender({ card: variant({ id: 'insects/vanessa-annabella' }) });
		late({ kind: 'view', view: battusWeb });
		await settle();

		expect(screen.queryByText('Where to next?')).toBeNull();
	});

	it('"See how it connects" takes the trail along', async () => {
		address.page.state = { trail: [before] };
		render(SpeciesCard, { card: battus });

		await fireEvent.click(screen.getByRole('link', { name: 'See how it connects' }));

		expect(goto).toHaveBeenCalledExactlyOnceWith('/app/?focus=insects%2Fbattus-philenor', {
			state: { trail: [before] },
			persistState: true
		});
		expect(takeArrival()).toBeUndefined();
	});
});

describe('StageArmour', () => {
	it('opens on the first defended stage, and each pill switches the note', async () => {
		render(SpeciesCard, { card: battus });

		const egg = battus.stages[0];
		const adult = battus.stages[3];
		if (!egg?.defence?.note || !adult?.defence?.note) throw new Error('the fixture lost its stages');
		expect(screen.getByRole('radio', { name: 'Egg', checked: true })).toBeTruthy();
		expect(screen.getByText(egg.defence.note)).toBeTruthy();

		await fireEvent.click(screen.getByRole('radio', { name: 'Adult' }));

		expect(screen.getByRole('radio', { name: 'Adult', checked: true })).toBeTruthy();
		expect(screen.getByText(adult.defence.note)).toBeTruthy();
		expect(screen.queryByText(egg.defence.note)).toBeNull();
	});
});

describe('PhotoViewer', () => {
	const second = {
		photo: '019b2a00-0003-7000-8000-000000000099',
		added: '2026-12-17T10:00:00Z',
		yours: true,
		observedOn: '2026-12-17T10:00:00Z'
	};

	it('shows the first photo large, counted, with its source', () => {
		render(SpeciesCard, { card: battus });

		expect(screen.getByText('1 of 1')).toBeTruthy();
		const photo = screen.getByRole('img', { name: 'Pipevine Swallowtail, from the catalog' });
		expect(photo.getAttribute('src')).toBe(`/photos/${battus.photos[0]?.photo}`);
	});

	it('a thumbnail switches the large photo, and a naturalist’s own says so', async () => {
		render(SpeciesCard, { card: variant({ photos: [...battus.photos, second], photoCount: 2 }) });

		await fireEvent.click(screen.getByRole('button', { name: 'Show photo 2' }));

		expect(screen.getByText('2 of 2')).toBeTruthy();
		expect(screen.getByRole('img', { name: 'Your photo, 17 Dec 2026' }).getAttribute('src')).toBe(
			`/photos/${second.photo}`
		);
	});

	it('says how many it shows when the species has more', () => {
		render(SpeciesCard, { card: variant({ photoCount: 30 }) });

		expect(screen.getByText('· 1 of 30 shown')).toBeTruthy();
	});
});
