import { fireEvent, render, screen } from '@testing-library/svelte';
import { describe, expect, it, vi } from 'vitest';
import type { InsectOrdersView, OrdersAnswer } from '#lib/api/index.ts';
import { orders } from '#lib/api/fixtures/orders.ts';
import Orders from './Orders.svelte';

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

const noMore = async (): Promise<OrdersAnswer> => ({ kind: 'failed' });

describe('Orders', () => {
	it('lists every order and spotlights the first', () => {
		render(Orders, { first: orders, picked: null, onpick: () => {}, loadPage: noMore });

		for (const order of orders.orders) {
			expect(screen.getByRole('button', { name: new RegExp(order.scientificName) })).toBeTruthy();
		}
		const first = orders.orders[0];
		if (!first) throw new Error('no orders');
		expect(screen.getByRole('heading', { level: 2, name: first.commonName ?? first.scientificName })).toBeTruthy();
	});

	it('spotlights the order the address names, and the one picked', async () => {
		const onpick = vi.fn();
		render(Orders, { first: orders, picked: 'lepidoptera', onpick, loadPage: noMore });

		expect(screen.getByRole('heading', { level: 2, name: 'butterflies and moths' })).toBeTruthy();
		expect(screen.getByText('Four stages: egg, larva, pupa, adult.')).toBeTruthy();
		await fireEvent.click(screen.getByRole('button', { name: /true bugs/ }));
		expect(screen.getByRole('heading', { level: 2, name: 'true bugs' })).toBeTruthy();
		expect(screen.getByText('Gradual: egg, nymph, adult.')).toBeTruthy();
		expect(onpick).toHaveBeenCalledWith('hemiptera');
	});

	it('says what the catalogue has not recorded yet', async () => {
		render(Orders, { first: orders, picked: 'odonata', onpick: () => {}, loadPage: noMore });

		expect(screen.getByRole('heading', { level: 2, name: 'Odonata' })).toBeTruthy();
		expect(screen.getByText('No common name in the catalogue yet.')).toBeTruthy();
		expect(screen.getByText('How it grows up is not recorded yet.')).toBeTruthy();
	});

	it('connects the spotlight to the web, centred on the order', () => {
		render(Orders, { first: orders, picked: 'lepidoptera', onpick: () => {}, loadPage: noMore });

		expect(screen.getByRole('link', { name: 'See how it connects' }).getAttribute('href')).toBe(
			'/app/?focus=insects%2Flepidoptera'
		);
	});

	it('counts each way of growing up and dims the rest', async () => {
		render(Orders, { first: orders, picked: null, onpick: () => {}, loadPage: noMore });

		const complete = orders.orders.filter((o) => o.growth?.kind === 'complete').length;
		const gradual = orders.orders.filter((o) => o.growth?.kind === 'gradual').length;
		expect(screen.getByRole('radio', { name: `All ${orders.orders.length}` })).toBeTruthy();
		await fireEvent.click(screen.getByRole('radio', { name: `Four stages (${complete})` }));
		expect(screen.getByRole('radio', { name: `Gradual (${gradual})` })).toBeTruthy();
		const dimmed = document.querySelectorAll('.card.dimmed');
		expect(dimmed.length).toBe(orders.orders.length - complete);
		expect(screen.getByRole('button', { name: /Odonata/ }).classList.contains('dimmed')).toBe(true);
	});

	it('loads the next page when there is more', async () => {
		const first: InsectOrdersView = { ...orders, orders: orders.orders.slice(0, 2), hasMore: true };
		const next: InsectOrdersView = { ...orders, orders: orders.orders.slice(2), pageNumber: 1, hasMore: false };
		const loadPage = vi.fn(async (): Promise<OrdersAnswer> => ({ kind: 'orders', view: next }));
		render(Orders, { first, picked: null, onpick: () => {}, loadPage });

		expect(screen.queryByRole('button', { name: /Odonata/ })).toBeNull();
		await fireEvent.click(screen.getByRole('button', { name: 'More orders' }));
		expect(loadPage).toHaveBeenCalledWith(1);
		expect(await screen.findByRole('button', { name: /Odonata/ })).toBeTruthy();
		expect(screen.queryByRole('button', { name: 'More orders' })).toBeNull();
	});
});
