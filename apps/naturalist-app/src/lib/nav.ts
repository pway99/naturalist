/** A page of this client, opened in place. */
interface AppEntry {
	label: string;
	/** The palette token of its dot. */
	dot: string;
	route: '/' | '/insects';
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
	{ label: 'Home', dot: '--dot-home', route: '/' },
	{ label: 'Identify', dot: '--dot-identify', console: '/identify' },
	{ label: 'Garden', dot: '--dot-garden', console: '/garden' },
	{ label: 'Soil', dot: '--dot-soil', console: '/soil' },
	{ label: 'Plants', dot: '--dot-plants', console: '/plants' },
	{ label: 'Insects', dot: '--dot-insects', route: '/insects' },
	{ label: 'Arachnids', dot: '--dot-arachnids', console: '/arachnids' },
	{ label: 'Chemistry', dot: '--dot-chemistry', console: '/chemistry' },
	{ label: 'Zones', dot: '--dot-zones', console: '/zones' },
	{ label: 'My journal', dot: '--dot-journal', console: '/journal' },
	// the console has no front page for its library; the Tree of Life leads to the rest
	{ label: 'Library', dot: '--dot-library', console: '/clades' }
];

/** The entry the page at `path` (inside the app, `/insects/battus-philenor`) belongs to, if the menu has one. */
export function currentEntry(path: string): Entry | undefined {
	return ENTRIES.find(
		(entry) =>
			'route' in entry && (path === entry.route || (entry.route !== '/' && path.startsWith(`${entry.route}/`)))
	);
}
