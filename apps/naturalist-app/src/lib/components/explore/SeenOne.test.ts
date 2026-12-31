import { render, screen, within } from '@testing-library/svelte';
import { describe, expect, it } from 'vitest';
import SeenOne from './SeenOne.svelte';

describe('SeenOne', () => {
	it('invites a sighting and a watch, both on the console', () => {
		render(SeenOne, { sightingUrl: '/journal/sightings/new?lookingFor=Triteleia+laxa' });

		const seen = within(screen.getByRole('region', { name: 'Have you seen one?' }));
		expect(seen.getAllByRole('link').map((link) => [link.textContent.trim().replace(/\s+/g, ' '), link.getAttribute('href'), link.getAttribute('rel')])).toEqual([
			['Record a sighting ↗ (opens the console)', '/journal/sightings/new?lookingFor=Triteleia+laxa', 'external'],
			['Watch a place ↗ (opens the console)', '/journal/stakeouts/zone/new', 'external']
		]);
	});

	it('is absent for what cannot be seen', () => {
		render(SeenOne, { sightingUrl: null });

		expect(screen.queryByText('Have you seen one?')).toBeNull();
		expect(screen.queryAllByRole('link')).toEqual([]);
	});
});
