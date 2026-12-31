import { fireEvent, render, screen } from '@testing-library/svelte';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { battus } from '#lib/api/fixtures/battus.ts';
import { orders } from '#lib/api/fixtures/orders.ts';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import { webs } from '#lib/api/index.ts';
import Home from '#lib/components/home/Home.svelte';
import Orders from '#lib/components/orders/Orders.svelte';
import SpeciesCard from '#lib/components/species/SpeciesCard.svelte';
import { reading } from '#lib/reading.svelte.ts';
import LevelPicker from './LevelPicker.svelte';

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

const picker = () => screen.getByRole<HTMLSelectElement>('combobox', { name: 'Reading level' });
const pick = (level: string) => fireEvent.change(picker(), { target: { value: level } });

describe('LevelPicker', () => {
	afterEach(() => {
		reading.depth = 'elementary';
		vi.restoreAllMocks();
	});

	it('offers the four levels in order, and shows the one in use', () => {
		render(LevelPicker);

		expect([...picker().options].map((option) => option.label)).toEqual([
			'Wonder',
			'Relationships',
			'How it works',
			'Science'
		]);
		expect(picker().selectedOptions[0]?.label).toBe('Relationships');
	});

	it('re-words the side card', async () => {
		render(LevelPicker);
		render(Home, { view: pipevine });
		const words = pipevine.nodes[0]?.description;
		if (!words) throw new Error('the fixture lost its description');
		expect(screen.getByText(words.elementary)).toBeTruthy();

		await pick('university');

		expect(screen.getByText(words.university)).toBeTruthy();
	});

	it('re-words the species card', async () => {
		vi.spyOn(webs, 'around').mockResolvedValue({ kind: 'failed' });
		render(LevelPicker);
		render(SpeciesCard, { card: battus });

		await pick('university');

		expect(screen.getByText(battus.description.university)).toBeTruthy();
	});

	it('re-words the order in the spotlight', async () => {
		const order = orders.orders[0];
		if (!order) throw new Error('no orders');
		render(LevelPicker);
		render(Orders, { first: orders, picked: null, onpick: () => {}, loadPage: async () => ({ kind: 'failed' }) });
		expect(screen.getByText(order.description.elementary)).toBeTruthy();

		await pick('university');

		expect(screen.getByText(order.description.university)).toBeTruthy();
	});
});
