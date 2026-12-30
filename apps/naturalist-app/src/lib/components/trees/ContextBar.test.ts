import { fireEvent, render, screen, within } from '@testing-library/svelte';
import { describe, expect, it, vi } from 'vitest';
import type { InsectTrees } from '#lib/api/index.ts';
import { battus } from '#lib/api/fixtures/battus.ts';
import { orders } from '#lib/api/fixtures/orders.ts';
import ContextBar from './ContextBar.svelte';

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

const trees: InsectTrees = orders.trees;

describe('ContextBar', () => {
	it('opens on the field-guide clades, down to the clade the page is about', () => {
		const { container } = render(ContextBar, { trees, title: 'How do we get to insects?' });

		const boxes = [...container.querySelectorAll('.box')].map((box) => box.textContent?.trim());
		expect(boxes).toEqual(trees.clades.map((step) => step.label));
		expect(container.querySelector('.box.current')?.textContent?.trim()).toBe('Insecta');
		expect(screen.getByRole('radio', { name: 'Field-guide clades', checked: true })).toBeTruthy();
	});

	it('offers the narrower clades of a step', () => {
		render(ContextBar, { trees, title: 'How do we get to insects?' });

		const insecta = trees.clades.at(-1);
		if (!insecta) throw new Error('no clades');
		expect(screen.getByLabelText(`Narrower clades of ${insecta.label}`)).toBeTruthy();
		for (const child of insecta.narrower) expect(screen.getByText(child.label)).toBeTruthy();
	});

	it('closes an open menu on Escape, and gives its button the focus back', async () => {
		render(ContextBar, { trees, title: 'How do we get to insects?' });
		const summary = screen.getByLabelText(`Narrower clades of ${trees.clades.at(-1)?.label}`);
		const menu = summary.closest('details');
		if (!menu) throw new Error('no menu');
		menu.open = true;

		await fireEvent.keyDown(document.body, { key: 'Escape' });

		expect(menu.open).toBe(false);
		expect(document.activeElement).toBe(summary);
	});

	it('marks each lineage step with its rank, or as a clade, and folds the long middle', async () => {
		render(ContextBar, { trees: battus.trees, title: 'Where it sits' });
		await fireEvent.click(screen.getByRole('radio', { name: 'Evolutionary lineage' }));

		const lineage = within(screen.getByRole('list', { name: 'Evolutionary lineage' }));
		const folded = battus.trees.lineage.length - 5;
		expect(lineage.getByText('Eukaryota')).toBeTruthy();
		expect(lineage.queryByText('Arthropoda')).toBeNull();
		await fireEvent.click(lineage.getByRole('button', { name: `› ${folded} more` }));
		expect(lineage.getByText('Arthropoda')).toBeTruthy();
		expect(lineage.getAllByText('clade').length).toBeGreaterThan(0);
		await fireEvent.click(lineage.getByRole('button', { name: 'fewer' }));
		expect(lineage.queryByText('Arthropoda')).toBeNull();
	});

	it('lays out the Linnaean ranks with the other catalogues at a rank', async () => {
		render(ContextBar, { trees, title: 'How do we get to insects?' });
		await fireEvent.click(screen.getByRole('radio', { name: 'Linnaean ranks' }));

		const ranks = within(screen.getByRole('list', { name: 'Linnaean ranks' }));
		expect(ranks.getByText('Kingdom')).toBeTruthy();
		expect(ranks.getByText('Insecta').closest('.box')?.classList.contains('current')).toBe(true);
		expect(screen.getByLabelText('Other class catalogues')).toBeTruthy();
		expect(ranks.getByText('Arachnida')).toBeTruthy();
		expect(ranks.queryByRole('link')).toBeNull();
	});

	it('ends the clades row with a gap when the entity has no clade of its own', () => {
		const { container } = render(ContextBar, { trees: { ...trees, gap: 'Battus philenor' }, title: 'Where it sits' });

		expect(screen.getByText(/Battus philenor — not yet placed/)).toBeTruthy();
		expect(container.querySelector('.box.current')).toBeNull();
	});

	it('steps the boxes in when motion is allowed', () => {
		const { container } = render(ContextBar, { trees, title: 'How do we get to insects?' });

		expect(container.querySelectorAll('.step-in').length).toBe(trees.clades.length);
	});

	it('offers only the rows it has', () => {
		render(ContextBar, { trees: { ...trees, lineage: [], clades: [] }, title: 'How do we get to insects?' });

		expect(screen.getAllByRole('radio')).toEqual([screen.getByRole('radio', { name: 'Linnaean ranks' })]);
	});
});
