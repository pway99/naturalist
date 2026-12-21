import { render } from '@testing-library/svelte';
import { describe, expect, it, vi } from 'vitest';
import { orders } from '#lib/api/fixtures/orders.ts';
import ContextBar from './ContextBar.svelte';

// The reader asked for reduced motion. Svelte reads the query once, when svelte/motion loads, so it is answered
// before any import, in a file of its own.
vi.hoisted(() => {
	Object.defineProperty(window, 'matchMedia', {
		configurable: true,
		value: (query: string) => ({
			matches: query.includes('prefers-reduced-motion'),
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

describe('ContextBar under reduced motion', () => {
	it('shows every box at once', () => {
		const { container } = render(ContextBar, { trees: orders.trees, title: 'How do we get to insects?' });

		expect(container.querySelectorAll('.box').length).toBe(orders.trees.clades.length);
		expect(container.querySelectorAll('.step-in').length).toBe(0);
	});
});
