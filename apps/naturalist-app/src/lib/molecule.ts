/** The part of a 3Dmol.js viewer the app uses. */
export interface MoleculeViewer {
	resize(): void;
	removeAllModels(): void;
	addModel(molfile: string, format: 'sdf'): void;
	setStyle(selection: object, style: object): void;
	zoomTo(): void;
	render(): void;
	spin(axis: 'y' | false, speed?: number): void;
}

interface Library {
	createViewer(element: HTMLElement, config: { backgroundColor: string }): MoleculeViewer | null;
}

declare global {
	interface Window {
		$3Dmol?: Library;
	}
}

// The Spring app's own copy, which the console's compound pages draw with.
const LIBRARY = '/js/vendor/3dmol/3Dmol-min.js';
let loading: Promise<Library> | undefined;

function library(): Promise<Library> {
	loading ??= new Promise<Library>((resolve, reject) => {
		const script = document.createElement('script');
		script.src = LIBRARY;
		script.onload = () => (window.$3Dmol ? resolve(window.$3Dmol) : reject(new Error('3Dmol did not load')));
		script.onerror = () => reject(new Error('3Dmol did not load'));
		document.head.appendChild(script);
	}).catch((error: unknown) => {
		// a failed load is tried again with the next model
		loading = undefined;
		throw error;
	});
	return loading;
}

/** A viewer drawing in `element`. Rejects when the library cannot load or the browser has no WebGL. */
export async function createViewer(element: HTMLElement): Promise<MoleculeViewer> {
	const viewer = (await library()).createViewer(element, { backgroundColor: 'white' });
	if (!viewer) throw new Error('3Dmol could not create a viewer');
	return viewer;
}

/** Puts one molecule in the viewer, in place of any other, turning slowly unless the reader asked for less motion. */
export function drawMolecule(viewer: MoleculeViewer, molfile: string): void {
	viewer.resize();
	viewer.removeAllModels();
	viewer.addModel(molfile, 'sdf');
	viewer.setStyle({}, { stick: { radius: 0.14 }, sphere: { scale: 0.25 } });
	viewer.zoomTo();
	viewer.render();
	if (!window.matchMedia('(prefers-reduced-motion: reduce)').matches) viewer.spin('y', 0.5);
}
