/** A page of this client, opened in place. */
interface AppEntry {
	label: string;
	/** The palette token of its dot. */
	dot: string;
	route: '/' | '/insects' | '/more';
	/** Further routes that belong to it. */
	covers?: readonly string[];
}

/** A front door of the console, opened as a whole page. */
interface ConsoleEntry {
	label: string;
	dot: string;
	console: string;
}

export type Entry = AppEntry | ConsoleEntry;

/**
 * The menu. When the app gains a screen, its entry goes from `console` to `route` here. Which console pages need a
 * sign-in is not said: the server decides, and asks for one.
 */
export const ENTRIES: readonly Entry[] = [
	{ label: 'Explore', dot: '--dot-explore', route: '/' },
	{ label: 'Places', dot: '--dot-places', console: '/zones' },
	{ label: 'Garden', dot: '--dot-garden', console: '/garden' },
	{ label: 'Identify', dot: '--dot-identify', console: '/identify' },
	{ label: 'My journal', dot: '--dot-journal', console: '/journal' },
	{ label: 'More', dot: '--dot-more', route: '/more', covers: ['/insects'] }
];

/** The rest, on the More page, a line on each. */
export const MORE: readonly (Entry & { line: string })[] = [
	{
		label: 'Insects',
		dot: '--dot-insects',
		route: '/insects',
		line: 'The orders of six-legged animals, and how they grow up.'
	},
	{ label: 'Plants', dot: '--dot-plants', console: '/plants', line: 'What grows here, and who depends on it.' },
	{
		label: 'Arachnids',
		dot: '--dot-arachnids',
		console: '/arachnids',
		line: 'Spiders and their eight-legged relatives.'
	},
	{ label: 'Vertebrates', dot: '--dot-vertebrates', console: '/vertebrates', line: 'Birds and reptiles.' },
	{
		label: 'Chemistry',
		dot: '--dot-chemistry',
		console: '/chemistry',
		line: 'What plants make, and what garden products contain.'
	},
	{ label: 'Soil', dot: '--dot-soil', console: '/soil', line: 'What the ground holds, and how it is measured.' },
	// the console has no front page for its library; the Tree of Life leads to the rest
	{
		label: 'Library',
		dot: '--dot-library',
		console: '/clades',
		line: 'The tree of life, and where our facts come from.'
	}
];

const within = (path: string, route: string) => path === route || (route !== '/' && path.startsWith(`${route}/`));

/** The menu entry the page at `path` (inside the app, `/insects/battus-philenor`) belongs to, if there is one. */
export function currentEntry(path: string): Entry | undefined {
	return ENTRIES.find(
		(entry) => 'route' in entry && [entry.route, ...(entry.covers ?? [])].some((route) => within(path, route))
	);
}
