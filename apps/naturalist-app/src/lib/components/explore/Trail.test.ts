import { fireEvent, render, screen, within } from '@testing-library/svelte';
import { describe, expect, it, vi } from 'vitest';
import type { Stop } from '#lib/trail.ts';
import Trail from './Trail.svelte';

const trail: Stop[] = [
	{ id: 'insects/battus-philenor', label: 'Pipevine Swallowtail' },
	{ id: 'plants/aristolochia-californica', label: "California Dutchman's pipe" },
	{ id: 'chemistry/aristolochic-acid-i', label: 'Aristolochic Acid I' }
];
const show = (stops: Stop[], more = {}) => {
	const onback = vi.fn();
	render(Trail, { trail: stops, current: 'Pipevine Swallowtail', onback, ...more });
	return onback;
};
const yours = () => within(screen.getByRole('navigation', { name: 'Your trail' }));

describe('Trail', () => {
	it('shows the stops in order, and the current one', () => {
		show(trail);

		expect(yours().getAllByRole('listitem').map((item) => item.textContent.trim())).toEqual([
			...trail.map((stop) => stop.label),
			'Pipevine Swallowtail'
		]);
		expect(yours().getAllByRole('link').map((link) => link.getAttribute('href'))).toEqual(
			trail.map((stop) => `/app/?focus=${encodeURIComponent(stop.id)}`)
		);
		const here = yours().getAllByRole('listitem').at(-1)?.querySelector('[aria-current]');
		expect(here?.textContent).toBe('Pipevine Swallowtail');
	});

	it('is absent before the first move', () => {
		show([]);

		expect(screen.queryByRole('navigation')).toBeNull();
	});

	it('goes back to a stop by its place, not by its name', async () => {
		const onback = show(trail);

		await fireEvent.click(yours().getByRole('link', { name: 'Pipevine Swallowtail' }));

		expect(onback).toHaveBeenCalledExactlyOnceWith(0);
	});

	it('says when a stop could not be had', () => {
		show(trail, { refused: 'It could not be drawn just now.' });

		expect(yours().getByText('It could not be drawn just now.')).toBeTruthy();
	});
});
