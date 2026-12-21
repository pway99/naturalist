import { render, screen } from '@testing-library/svelte';
import { describe, expect, it } from 'vitest';
import ComingSoon from './ComingSoon.svelte';

describe('ComingSoon', () => {
	it('names the app', () => {
		render(ComingSoon);

		expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('The amateur Naturalist');
	});

	it('links back to the console with a full page load', () => {
		render(ComingSoon);

		const link = screen.getByRole('link', { name: 'Go to the naturalist console' });
		expect(link.getAttribute('href')).toBe('/');
		expect(link.getAttribute('rel')).toBe('external');
	});
});
