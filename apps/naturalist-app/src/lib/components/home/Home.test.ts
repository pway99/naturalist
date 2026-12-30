import { render, screen, within } from '@testing-library/svelte';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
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

	it('opens with one heading', () => {
		expect(screen.getAllByRole('heading', { level: 1 }).map((h) => h.textContent)).toEqual(['Follow the thread']);
	});

	it('says the ages to a screen reader only', () => {
		expect(screen.getByRole('radio', { name: /Relationships.*6 to 11/ })).toBeTruthy();
		expect(screen.getByText('6 to 11').classList.contains('hidden')).toBe(true);
	});

	it('offers three places to go next', () => {
		const next = within(screen.getByRole('region', { name: 'Where to next?' }));
		expect(next.getAllByRole('link').map((a) => a.getAttribute('href'))).toEqual([
			'/app/insects',
			'/zones',
			'/app/?focus=chemistry%2Faristolochic-acid-i'
		]);
		expect(next.getByRole('link', { name: /Explore a place/ }).getAttribute('rel')).toBe('external');
	});
});
