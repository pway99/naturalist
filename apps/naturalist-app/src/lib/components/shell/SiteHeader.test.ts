import { fireEvent, render, screen } from '@testing-library/svelte';
import { tick } from 'svelte';
import { describe, expect, it, vi } from 'vitest';
import SiteHeader from './SiteHeader.svelte';

const navigation = vi.hoisted(() => ({ arrived: () => {} }));
vi.mock('$app/navigation', () => ({
	afterNavigate: (callback: () => void) => {
		navigation.arrived = callback;
	}
}));

/** The router's word that a navigation has finished. */
async function arrive() {
	navigation.arrived();
	await tick();
}

const menuButton = () => screen.getByRole('button', { name: 'Menu' });
/** What the button says, once the list it controls is seen to agree. */
const open = () => {
	const expanded = menuButton().getAttribute('aria-expanded');
	expect(String(document.getElementById('site-menu')?.classList.contains('open'))).toBe(expanded);
	return expanded;
};

describe('SiteHeader', () => {
	it('names the site and links it home', () => {
		render(SiteHeader, { path: '/insects' });

		expect(screen.getByRole('link', { name: 'The Backyard Naturalist' }).getAttribute('href')).toBe('/app/');
	});

	it('marks the current entry alone', () => {
		render(SiteHeader, { path: '/insects/battus-philenor' });

		const current = screen.getAllByRole('link').filter((link) => link.hasAttribute('aria-current'));
		expect(current.map((link) => link.textContent?.trim())).toEqual(['More']);
		expect(current[0]?.getAttribute('aria-current')).toBe('page');
	});

	it('says which entries open the console, and loads them as whole pages', () => {
		render(SiteHeader, { path: '/' });

		const places = screen.getByRole('link', { name: 'Places (opens the console)' });
		expect(places.getAttribute('href')).toBe('/zones');
		expect(places.getAttribute('rel')).toBe('external');
		expect(screen.getByRole('link', { name: 'More' }).hasAttribute('rel')).toBe(false);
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
		const places = screen.getByRole('link', { name: /Places/ });
		places.focus();

		await fireEvent.keyDown(places, { key: 'Escape' });

		expect(open()).toBe('false');
		expect(document.activeElement).toBe(menuButton());
	});

	it('closes when the keyboard leaves it, so that it never covers what has the focus', async () => {
		render(SiteHeader, { path: '/' });
		await fireEvent.click(menuButton());
		const places = screen.getByRole('link', { name: /Places/ });

		await fireEvent.focusOut(menuButton(), { relatedTarget: places });
		expect(open()).toBe('true');
		// another window took the focus: the visitor has gone nowhere on the page
		await fireEvent.focusOut(places, { relatedTarget: null });
		expect(open()).toBe('true');
		await fireEvent.focusOut(places, { relatedTarget: document.body });
		expect(open()).toBe('false');
	});

	it('closes on a press outside it, and not on one inside', async () => {
		render(SiteHeader, { path: '/' });
		await fireEvent.click(menuButton());

		await fireEvent.pointerDown(screen.getByRole('link', { name: /Places/ }));
		expect(open()).toBe('true');
		await fireEvent.pointerDown(document.body);
		expect(open()).toBe('false');
	});

	it('has one control for the reading level, in reach with the menu closed', () => {
		render(SiteHeader, { path: '/' });

		expect(open()).toBe('false');
		const pickers = screen.getAllByRole('combobox');
		expect(pickers).toHaveLength(1);
		expect(screen.getByRole('combobox', { name: 'Reading level' })).toBe(pickers[0]);
		expect(pickers[0]?.closest('nav')).toBeNull();
	});

	it('closes after every navigation, and stays closed on the way back', async () => {
		const { rerender } = render(SiteHeader, { path: '/' });
		await fireEvent.click(menuButton());

		await rerender({ path: '/insects' });
		await arrive();
		expect(open()).toBe('false');
		await rerender({ path: '/' });
		await arrive();
		expect(open()).toBe('false');
	});
});
