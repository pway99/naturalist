import { describe, expect, it, vi } from 'vitest';
import { Reading } from './reading.svelte.ts';

const holding = (word: string | null) => ({ getItem: vi.fn(() => word), setItem: vi.fn() });

describe('Reading', () => {
	it('starts on Relationships', () => {
		expect(new Reading(holding(null)).depth).toBe('elementary');
	});

	it('starts on what was stored, and stores what is picked', () => {
		const storage = holding('university');
		const reading = new Reading(storage);
		expect(reading.depth).toBe('university');

		reading.depth = 'preschool';

		expect(reading.depth).toBe('preschool');
		expect(storage.getItem).toHaveBeenCalledWith('naturalist.level');
		expect(storage.setItem).toHaveBeenCalledExactlyOnceWith('naturalist.level', 'preschool');
	});

	it.each(['graduate', '', 'toString'])('ignores a stored word that is no level: %j', (word) => {
		expect(new Reading(holding(word)).depth).toBe('elementary');
	});

	it('works when storage throws, on reading and on writing', () => {
		const refuse = () => {
			throw new DOMException('blocked', 'SecurityError');
		};
		const reading = new Reading({ getItem: refuse, setItem: refuse });
		expect(reading.depth).toBe('elementary');

		reading.depth = 'university';

		expect(reading.depth).toBe('university');
	});

	it('works when the browser refuses the storage itself', () => {
		const blocked = vi.spyOn(globalThis, 'localStorage', 'get').mockImplementation(() => {
			throw new DOMException('blocked', 'SecurityError');
		});
		const reading = new Reading();
		reading.depth = 'secondary';

		expect(reading.depth).toBe('secondary');
		blocked.mockRestore();
	});
});
