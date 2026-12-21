import { apiClient } from './client';
import type { InsectOrdersView, InsectSpeciesView, Problem } from './index';

/** What the species card can be handed: the card, no species by that name, or a call that failed. */
export type SpeciesAnswer =
	| { kind: 'card'; card: InsectSpeciesView }
	| { kind: 'not-found' }
	| { kind: 'failed'; problem?: Problem };

/** The species card for `slug`, as whoever is signed in sees it (the session cookie goes with the call). */
export async function loadInsectSpecies(slug: string, fetchFn?: typeof fetch): Promise<SpeciesAnswer> {
	try {
		const { data, error, response } = await apiClient(fetchFn).GET('/api/v1/insects/species/{slug}', {
			params: { path: { slug } }
		});
		if (data) return { kind: 'card', card: data };
		if (response.status === 404) return { kind: 'not-found' };
		return { kind: 'failed', problem: error };
	} catch {
		return { kind: 'failed' };
	}
}

/** What the orders screen can be handed: a page of orders with the tree rows, or a call that failed. */
export type OrdersAnswer = { kind: 'orders'; view: InsectOrdersView } | { kind: 'failed'; problem?: Problem };

/** The page `page` of the insect orders (the first is 0), with the tree rows down to Class Insecta. */
export async function loadInsectOrders(page: number, fetchFn?: typeof fetch): Promise<OrdersAnswer> {
	try {
		const { data, error } = await apiClient(fetchFn).GET('/api/v1/insects/orders', {
			params: { query: { page } }
		});
		if (data) return { kind: 'orders', view: data };
		return { kind: 'failed', problem: error };
	} catch {
		return { kind: 'failed' };
	}
}
