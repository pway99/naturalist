import { fireEvent, render, screen } from '@testing-library/svelte';
import { describe, expect, it } from 'vitest';
import SiteHeader from './SiteHeader.svelte';

const menuButton = () => screen.getByRole('button', { name: 'Menu' });
const open = () => menuButton().getAttribute('aria-expanded');

describe('SiteHeader', () => {
	it('names the site and links it home', () => {
		render(SiteHeader, { path: '/insects' });

		expect(screen.getByRole('link', { name: 'The Backyard Naturalist' }).getAttribute('href')).toBe('/app/');
	});

	it('marks the current entry alone', () => {
		render(SiteHeader, { path: '/insects/battus-philenor' });

		const current = screen.getAllByRole('link').filter((link) => link.hasAttribute('aria-current'));
		expect(current.map((link) => link.textContent?.trim())).toEqual(['Insects']);
		expect(current[0]?.getAttribute('aria-current')).toBe('page');
	});

	it('says which entries open the console, and loads them as whole pages', () => {
		render(SiteHeader, { path: '/' });

		const plants = screen.getByRole('link', { name: 'Plants (opens the console)' });
		expect(plants.getAttribute('href')).toBe('/plants');
		expect(plants.getAttribute('rel')).toBe('external');
		expect(screen.getByRole('link', { name: 'Insects' }).hasAttribute('rel')).toBe(false);
	});

	it('opens and closes the menu from its button', async () => {
		render(SiteHeader, { path: '/' });

		expect(open()).toBe('false');
		await fireEvent.click(menuButton());
		expect(open()).toBe('true');
		await fireEvent.click(menuButton());
		expect(open()).toBe('false');
	});

	it('closes on Escape and gives the focus back to the button', async () => {
		render(SiteHeader, { path: '/' });
		await fireEvent.click(menuButton());
		const plants = screen.getByRole('link', { name: /Plants/ });
		plants.focus();

		await fireEvent.keyDown(plants, { key: 'Escape' });

		expect(open()).toBe('false');
		expect(document.activeElement).toBe(menuButton());
	});

	it('closes when the page changes', async () => {
		const { rerender } = render(SiteHeader, { path: '/' });
		await fireEvent.click(menuButton());

		await rerender({ path: '/insects' });

		expect(open()).toBe('false');
	});
});
