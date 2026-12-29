import { fireEvent, render, screen } from '@testing-library/svelte';
import { describe, expect, it, vi } from 'vitest';
import PillSwitch from './PillSwitch.svelte';

const options = [
	{ value: 'a', label: 'First' },
	{ value: 'b', label: 'Second', hint: 'with a hint' }
];

describe('PillSwitch', () => {
	it('is one named group of native radios, with the value checked', () => {
		render(PillSwitch, { legend: 'Which one', options, value: 'a', onpick: () => {} });

		expect(screen.getByRole('group', { name: 'Which one' })).toBeTruthy();
		const radios = screen.getAllByRole<HTMLInputElement>('radio');
		expect(radios.map((radio) => radio.type)).toEqual(['radio', 'radio']);
		expect(new Set(radios.map((radio) => radio.name)).size).toBe(1);
		expect(radios.map((radio) => radio.checked)).toEqual([true, false]);
		expect(screen.getByRole('radio', { name: 'Second with a hint' })).toBeTruthy();
	});

	it('keeps two switches on one page apart', () => {
		render(PillSwitch, { legend: 'One', options, value: 'a', onpick: () => {} });
		render(PillSwitch, { legend: 'Two', options, value: 'b', onpick: () => {} });

		const names = screen.getAllByRole<HTMLInputElement>('radio').map((radio) => radio.name);
		expect(new Set(names).size).toBe(2);
	});

	it('reports a choice once', async () => {
		const onpick = vi.fn();
		render(PillSwitch, { legend: 'Which one', options, value: 'a', onpick });

		await fireEvent.click(screen.getByRole('radio', { name: /Second/ }));

		expect(onpick.mock.calls).toEqual([['b']]);
	});
});
