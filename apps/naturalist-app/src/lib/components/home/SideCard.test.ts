import { fireEvent, render, screen } from '@testing-library/svelte';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import { nodeOf, pipevineWithUnknown } from '#lib/api/fixtures/variants.ts';
import { DEPTHS, type Depth } from '#lib/depth.ts';
import DepthPills from './DepthPills.svelte';
import Home from './Home.svelte';
import SideCard from './SideCard.svelte';

const focus = nodeOf(pipevine, 'plants/aristolochia-californica');
const swallowtail = nodeOf(pipevine, 'insects/battus-philenor');
const unknown = nodeOf(pipevineWithUnknown, 'insects/papilio-zelicaon');

function text(node: { description: Record<Depth, string> | null }, depth: Depth): string {
	if (!node.description) throw new Error('no description');
	return node.description[depth].slice(0, 40);
}

describe('SideCard', () => {
	afterEach(() => vi.unstubAllGlobals());

	for (const { key, label } of DEPTHS) {
		it(`shows the ${label} level's text`, () => {
			render(SideCard, { view: pipevine, node: focus, depth: key });

			expect(screen.getByText(text(focus, key), { exact: false })).toBeTruthy();
		});
	}

	it('shows the relationship to the focus, at the depth', () => {
		render(SideCard, { view: pipevine, node: swallowtail, depth: 'preschool' });

		expect(screen.getByRole('heading', { level: 3 }).textContent).toBe(
			"Pipevine Swallowtail larva eats California Dutchman's pipe"
		);
		const eats = pipevine.links.find((link) => link.label === 'larva eats');
		expect(screen.getByText(text({ description: eats?.why ?? null }, 'preschool'), { exact: false })).toBeTruthy();
	});

	it('shows the photo of an entry that has one', () => {
		render(SideCard, { view: pipevine, node: swallowtail, depth: 'elementary' });

		expect(screen.getByRole('img', { name: 'Pipevine Swallowtail' }).getAttribute('src')).toBe(
			`/photos/${swallowtail.photo}/tile`
		);
	});

	it('shows no photo for an entry without one', () => {
		render(SideCard, { view: pipevineWithUnknown, node: unknown, depth: 'elementary' });

		expect(screen.queryByRole('img')).toBeNull();
	});

	it('shows a compound its 3D model', () => {
		const acid = nodeOf(pipevine, 'chemistry/aristolochic-acid-ii');
		const answer = vi.fn(async () => new Response('', { status: 404 }));
		vi.stubGlobal('fetch', answer);

		render(SideCard, { view: pipevine, node: acid, depth: 'elementary' });

		expect(screen.getByRole('img', { name: '3D model of Aristolochic Acid II' })).toBeTruthy();
		expect(answer).toHaveBeenCalledWith('/chemistry/aristolochic-acid-ii/structure.sdf');
	});

	it('an uncatalogued node says so instead of a description', () => {
		render(SideCard, { view: pipevineWithUnknown, node: unknown, depth: 'elementary' });

		expect(screen.getByText('Not catalogued yet.')).toBeTruthy();
		expect(screen.queryByRole('link', { name: 'Open the full page' })).toBeNull();
	});

	it('an inherited link names its owner', () => {
		render(SideCard, { view: pipevineWithUnknown, node: unknown, depth: 'elementary' });

		expect(screen.getByText('Inherited from Papilionidae.')).toBeTruthy();
	});

	it('opens a console page with a full page load', () => {
		render(SideCard, { view: pipevine, node: focus, depth: 'elementary' });

		const open = screen.getByRole('link', { name: 'Open the full page' });
		expect(open.getAttribute('href')).toBe('/plants/aristolochia-californica');
		expect(open.getAttribute('rel')).toBe('external');
	});

	it('opens a page of the client in place', () => {
		render(SideCard, { view: pipevine, node: swallowtail, depth: 'elementary' });

		const open = screen.getByRole('link', { name: 'Open the card' });
		expect(open.getAttribute('href')).toBe('/app/insects/battus-philenor');
		expect(open.getAttribute('rel')).toBeNull();
		expect(screen.queryByRole('link', { name: 'Open the full page' })).toBeNull();
	});

	it('"Follow this thread" asks for the new focus in the URL', () => {
		render(SideCard, { view: pipevine, node: swallowtail, depth: 'elementary' });

		const follow = screen.getByRole('link', { name: 'Follow this thread' });
		expect(follow.getAttribute('href')).toMatch(/\?focus=insects%2Fbattus-philenor$/);
		// a refusal preloaded by a pointer resting on it would be handed to the next try
		expect(follow.getAttribute('data-sveltekit-preload-data')).toBe('false');
	});

	it('says why a genus or a family has no web to move to', () => {
		render(SideCard, { view: pipevine, node: { ...swallowtail, focusable: false }, depth: 'elementary' });

		expect(screen.getByText('This one has no web of its own.')).toBeTruthy();
		expect(screen.queryByRole('link', { name: 'Follow this thread' })).toBeNull();
	});

	it('takes a new picture for the next entry', async () => {
		const { rerender } = render(SideCard, { view: pipevine, node: swallowtail, depth: 'elementary' });
		const before = screen.getByRole('img');

		await rerender({ node: { ...swallowtail, label: 'Another', photo: 'another-photo' } });

		expect(screen.getByRole('img', { name: 'Another' })).not.toBe(before);
	});

	it('offers no thread to follow from the focus itself', () => {
		render(SideCard, { view: pipevine, node: focus, depth: 'elementary' });

		expect(screen.queryByRole('link', { name: 'Follow this thread' })).toBeNull();
	});
});

describe('DepthPills', () => {
	it('labels each pill with its words and ages', () => {
		render(DepthPills, { depth: 'elementary' });

		const pills = screen.getAllByRole('radio');
		expect(pills.map((pill) => pill.closest('label')?.textContent?.replace(/\s+/g, ' ').trim())).toEqual([
			'Wonder under 6',
			'Relationships 6 to 11',
			'How it works 12 to 18',
			'Science 18 and up'
		]);
		expect(screen.getByRole('radio', { name: /Relationships/, checked: true })).toBeTruthy();
	});

	it('re-words the card when a pill is pressed', async () => {
		render(Home, { view: pipevine });

		await fireEvent.click(screen.getByRole('radio', { name: /Science/ }));

		expect(screen.getByText(text(focus, 'university'), { exact: false })).toBeTruthy();
	});
});
