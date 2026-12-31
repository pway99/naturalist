import { fireEvent, render, screen } from '@testing-library/svelte';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import { webs } from '#lib/api/index.ts';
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

describe('Home', () => {
	beforeEach(() => {
		render(Home, { view: pipevine });
	});

	afterEach(() => vi.restoreAllMocks());

	it('opens with one heading', () => {
		expect(screen.getAllByRole('heading', { level: 1 }).map((h) => h.textContent)).toEqual(['Follow the thread']);
	});

	it('does not preload a web from a link: a refusal would be handed to the next try', () => {
		for (const link of document.querySelectorAll('a[href*="?focus="]')) {
			expect(link.getAttribute('data-sveltekit-preload-data')).toBe('false');
		}
	});

	it('leads in with the questions and the web', () => {
		expect(screen.getByText('Pick a question, or tap anything in the web.')).toBeTruthy();
	});

	it('reads in the order of a phone: the card, its questions, the web', () => {
		const card = screen.getByRole('heading', { level: 2, name: "California Dutchman's pipe" });
		const questions = screen.getByRole('region', { name: 'Where to next?' });
		const seen = screen.getByRole('region', { name: 'Have you seen one?' });
		const web = screen.getByRole('group', { name: /^Relationship web/ });
		const inOrder = [card, questions, seen, web];
		for (const [i, part] of inOrder.slice(1).entries()) {
			expect(inOrder[i]?.compareDocumentPosition(part)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
		}
	});

	it('asks of the centre, and offers a sighting of it, whatever circle is shown', async () => {
		vi.spyOn(webs, 'around').mockResolvedValue({ kind: 'failed' });
		await fireEvent.click(screen.getByRole('button', { name: 'Compound: Aristolochic Acid I' }));
		await new Promise((done) => setTimeout(done));

		expect(screen.getByRole('heading', { level: 2, name: 'Aristolochic Acid I' })).toBeTruthy();
		expect(screen.getByRole('heading', { level: 3, name: 'What does it make?' })).toBeTruthy();
		expect(screen.getByRole('region', { name: 'Have you seen one?' })).toBeTruthy();
	});
});

it('a compound in the centre has no "Have you seen one?"', () => {
	render(Home, { view: { ...pipevine, focus: 'chemistry/aristolochic-acid-i', questions: [] } });

	expect(screen.queryByText('Have you seen one?')).toBeNull();
});
