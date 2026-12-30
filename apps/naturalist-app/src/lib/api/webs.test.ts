import { beforeEach, describe, expect, it, vi } from 'vitest';
import { battusWeb } from './fixtures/battus-web';
import type { GraphAnswer } from './graph';
import { Webs } from './webs';

const view: GraphAnswer = { kind: 'view', view: battusWeb };

describe('Webs', () => {
	const load = vi.fn(async (): Promise<GraphAnswer> => view);
	let webs: Webs;

	beforeEach(() => {
		load.mockClear();
		webs = new Webs(load);
	});

	it('fetches a web once, under the name asked and under its focus', async () => {
		await webs.around();
		await webs.around();
		expect(await webs.around('insects/battus-philenor')).toBe(view);
		expect(load).toHaveBeenCalledOnce();
	});

	it('shares a fetch that is still under way', async () => {
		await Promise.all([webs.around('insects/battus-philenor'), webs.around('insects/battus-philenor')]);
		expect(load).toHaveBeenCalledOnce();
	});

	it.each([{ kind: 'failed' }, { kind: 'not-found' }] as const)('asks again after $kind', async (refusal) => {
		load.mockResolvedValueOnce(refusal);
		expect(await webs.around('insects/battus-philenor')).toEqual(refusal);
		expect(await webs.around('insects/battus-philenor')).toBe(view);
	});
});
