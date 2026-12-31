import { render, screen, within } from '@testing-library/svelte';
import { describe, expect, it } from 'vitest';
import More from './More.svelte';

describe('More', () => {
	it('lists the rest of the catalogue in order, a line on each', () => {
		render(More);

		expect(screen.getByRole('heading', { level: 1, name: 'More' })).toBeTruthy();
		const items = screen.getAllByRole('listitem');
		const read = (item: HTMLElement) => [
			within(item).getByRole('heading').textContent.trim().split(/\s/)[0],
			within(item).getByRole('paragraph').textContent
		];
		expect(items.map(read)).toEqual([
			['Insects', 'The orders of six-legged animals, and how they grow up.'],
			['Plants', 'What grows here, and who depends on it.'],
			['Arachnids', 'Spiders and their eight-legged relatives.'],
			['Vertebrates', 'Birds and reptiles.'],
			['Chemistry', 'What plants make, and what garden products contain.'],
			['Soil', 'What the ground holds, and how it is measured.'],
			['Library', 'The tree of life, and where our facts come from.']
		]);
	});

	it('opens Insects in place, and marks the six that open the console', () => {
		render(More);

		const insects = screen.getByRole('link', { name: 'Insects' });
		expect(insects.getAttribute('href')).toBe('/app/insects');
		expect(insects.hasAttribute('rel')).toBe(false);
		const others = screen.getAllByRole('link', { name: /\(opens the console\)$/ });
		expect(others.map((link) => [link.getAttribute('href'), link.getAttribute('rel')])).toEqual(
			['/plants', '/arachnids', '/vertebrates', '/chemistry', '/soil', '/clades'].map((href) => [href, 'external'])
		);
	});
});
