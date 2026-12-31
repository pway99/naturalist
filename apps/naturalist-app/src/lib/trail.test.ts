import { describe, expect, it } from 'vitest';
import { backTo, onward, type Stop } from './trail.ts';

const stop = (id: string): Stop => ({ id, label: id.toUpperCase() });
const trail = ['a', 'b', 'c'].map(stop);

describe('the trail', () => {
	it('gains the stop just left, the same one twice if need be', () => {
		expect(onward([], stop('a'))).toEqual([stop('a')]);
		expect(onward(trail, stop('a'))).toEqual([...trail, stop('a')]);
	});

	it('keeps the last twenty', () => {
		const long = Array.from({ length: 20 }, (_, i) => stop(`s${i}`));
		const longer = onward(long, stop('new'));
		expect(longer).toHaveLength(20);
		expect(longer[0]).toEqual(stop('s1'));
		expect(longer.at(-1)).toEqual(stop('new'));
	});

	it('is cut at the stop gone back to', () => {
		expect(backTo(trail, 1)).toEqual([stop('a')]);
		expect(backTo(trail, 0)).toEqual([]);
	});
});
