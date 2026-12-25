import { render, screen, waitFor } from '@testing-library/svelte';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { loadStructure } from '#lib/api/index.ts';
import { createViewer, drawMolecule, type MoleculeViewer } from '#lib/molecule.ts';
import MoleculeModel from './MoleculeModel.svelte';

vi.mock('#lib/api/index.ts', () => ({ loadStructure: vi.fn() }));
vi.mock('#lib/molecule.ts', () => ({ createViewer: vi.fn(), drawMolecule: vi.fn() }));

const spin = vi.fn();
const viewer = { spin } as unknown as MoleculeViewer;
const acid = { url: '/chemistry/aristolochic-acid-i/structure.sdf', label: 'Aristolochic Acid I' };
const thymol = { url: '/chemistry/thymol/structure.sdf', label: 'Thymol' };

describe('MoleculeModel', () => {
	beforeEach(() => {
		vi.resetAllMocks();
		vi.mocked(createViewer).mockResolvedValue(viewer);
		vi.mocked(loadStructure).mockImplementation(async (url) => `molfile of ${url}`);
	});

	it('draws the molecule it is given', async () => {
		render(MoleculeModel, acid);

		await waitFor(() => expect(drawMolecule).toHaveBeenCalledWith(viewer, `molfile of ${acid.url}`));
		expect(screen.queryByText('Loading the 3D model…')).toBeNull();
	});

	it('draws only the last compound chosen, in one viewer', async () => {
		const { rerender } = render(MoleculeModel, acid);
		await rerender(thymol);

		await waitFor(() => expect(drawMolecule).toHaveBeenCalledWith(viewer, `molfile of ${thymol.url}`));
		expect(drawMolecule).toHaveBeenCalledTimes(1);
		expect(createViewer).toHaveBeenCalledTimes(1);
	});

	it('hides itself when there is no model to draw', async () => {
		vi.mocked(loadStructure).mockResolvedValue(null);
		const { container } = render(MoleculeModel, acid);

		await waitFor(() => expect(container.querySelector('figure.absent')).toBeTruthy());
		expect(createViewer).not.toHaveBeenCalled();
	});

	it('hides itself when the browser cannot draw it, and tries again with the next compound', async () => {
		vi.mocked(createViewer).mockRejectedValueOnce(new Error('no WebGL'));
		const { container, rerender } = render(MoleculeModel, acid);
		await waitFor(() => expect(container.querySelector('figure.absent')).toBeTruthy());

		await rerender(thymol);

		await waitFor(() => expect(drawMolecule).toHaveBeenCalledWith(viewer, `molfile of ${thymol.url}`));
		expect(container.querySelector('figure.absent')).toBeNull();
	});

	it('stops turning once it is gone', async () => {
		const { unmount } = render(MoleculeModel, acid);
		await waitFor(() => expect(drawMolecule).toHaveBeenCalled());

		unmount();

		expect(spin).toHaveBeenCalledWith(false);
	});
});
