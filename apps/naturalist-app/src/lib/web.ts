import type { GraphLink, GraphNode, RelationshipView } from '#lib/api/index.ts';

/** A node where the web draws it. */
export interface Placed {
	node: GraphNode;
	x: number;
	y: number;
	focus: boolean;
}

/** The two shapes of the web: `wide` beside the side card, `tall` on a phone. */
export type Shape = 'wide' | 'tall';

/** A canvas: its size, the ring's centre and radii, the circles' radii and the label's font size. */
export interface Frame {
	width: number;
	height: number;
	cy: number;
	rx: number;
	ry: number;
	node: number;
	focus: number;
	label: number;
}

export const FRAMES: Record<Shape, Frame> = {
	wide: { width: 640, height: 480, cy: 226, rx: 235, ry: 160, node: 20, focus: 32, label: 14 },
	tall: { width: 340, height: 520, cy: 246, rx: 122, ry: 190, node: 15, focus: 24, label: 13 }
};

/** The space between a circle and its label. */
export const LABEL_GAP = 4;
/** The distance between two lines of a label, in font sizes. */
export const LINE_HEIGHT = 1.15;
const LINE_LENGTH = 14;
/** How wide a character is taken to be, in font sizes. */
const CHARACTER = 0.5;

/**
 * The focus in the centre and its neighbours on a ring, ordered by kind and then label so the same answer is always
 * drawn the same way. A one-hop neighbourhood needs no layout library.
 */
export function place(view: RelationshipView, shape: Shape): Placed[] {
	const { width, cy, rx, ry } = FRAMES[shape];
	const cx = width / 2;
	const focus = view.nodes.find((node) => node.id === view.focus);
	const others = view.nodes
		.filter((node) => node.id !== view.focus)
		.sort((a, b) => a.kindLabel.localeCompare(b.kindLabel) || a.label.localeCompare(b.label));
	const placed: Placed[] = focus ? [{ node: focus, x: cx, y: cy, focus: true }] : [];
	others.forEach((node, index) => {
		const angle = -Math.PI / 2 + (2 * Math.PI * index) / others.length;
		placed.push({ node, x: cx + rx * Math.cos(angle), y: cy + ry * Math.sin(angle), focus: false });
	});
	return placed;
}

/** A circle's place and radius. */
export interface Spot {
	x: number;
	y: number;
	r: number;
}

/** Where the circles of a web are, by node id. */
export type Spots = ReadonlyMap<string, Spot>;

/** The spots of a placed web. */
export function spotsOf(placed: Placed[], shape: Shape): Spots {
	const frame = FRAMES[shape];
	return new Map(placed.map(({ node, x, y, focus }) => [node.id, { x, y, r: focus ? frame.focus : frame.node }]));
}

/**
 * Where a node sets out from: its place in `from`; else, being new, inside `origin` with no radius; else, when `origin`
 * was not drawn either, its place in `to`.
 */
export function startOf(id: string, from: Spots, to: Spots, origin: string): Spot | undefined {
	const before = from.get(id);
	if (before) return before;
	const inside = from.get(origin);
	return inside ? { x: inside.x, y: inside.y, r: 0 } : to.get(id);
}

/** The nodes of `to`, and no others, on their way there: at `t` 0 where each sets out, at 1 in its place. */
export function glide(from: Spots, to: Spots, origin: string): (t: number) => Spots {
	const paths = [...to].map(([id, end]) => ({ id, start: startOf(id, from, to, origin) ?? end, end }));
	return (t) => {
		// exact at both ends
		const mix = (a: number, b: number) => a * (1 - t) + b * t;
		return new Map(
			paths.map(({ id, start, end }) => [
				id,
				{ x: mix(start.x, end.x), y: mix(start.y, end.y), r: mix(start.r, end.r) }
			])
		);
	};
}

/** A label in lines of at most 14 characters, broken at spaces only: a longer word keeps its own line. */
export function wrapLabel(label: string): string[] {
	const lines: string[] = [];
	for (const word of label.split(/\s+/).filter(Boolean)) {
		const last = lines.at(-1);
		if (last !== undefined && last.length + 1 + word.length <= LINE_LENGTH) lines[lines.length - 1] = `${last} ${word}`;
		else lines.push(word);
	}
	return lines;
}

/** How far a label moves sideways from its circle so that a long word stays inside the canvas: mostly 0. */
export function labelShift(placed: Placed, shape: Shape): number {
	const { width, label } = FRAMES[shape];
	const longest = Math.max(0, ...wrapLabel(placed.node.label).map((line) => line.length));
	const half = (longest * CHARACTER * label) / 2;
	return Math.max(0, half - placed.x) - Math.max(0, placed.x + half - width);
}

/** The links between two nodes, either way round. */
export function linksBetween(view: RelationshipView, a: string, b: string): GraphLink[] {
	return view.links.filter(
		(link) => (link.from === a && link.to === b) || (link.from === b && link.to === a)
	);
}

/** Every link once, the focus's first, each group in the order the answer gives. */
export function listed(view: RelationshipView): GraphLink[] {
	const touchesFocus = (link: GraphLink) => link.from === view.focus || link.to === view.focus;
	return [...view.links.filter(touchesFocus), ...view.links.filter((link) => !touchesFocus(link))];
}

/** A node's label by id, for a link written as text. */
export function labelOf(view: RelationshipView, id: string): string {
	return view.nodes.find((node) => node.id === id)?.label ?? id;
}

/** What is said when the web around an entry could not be had. `name` is missing when nothing on the screen names it. */
export function notDrawn(name: string | undefined, centre: string): string {
	return `${name ? `The web around ${name}` : 'That web'} could not be drawn just now. You are still at ${centre}.`;
}

/** The kinds present, once each, in the payload's own words. */
export function kindsIn(view: RelationshipView): { kind: string | null; kindLabel: string }[] {
	const seen = new Map<string, { kind: string | null; kindLabel: string }>();
	for (const node of view.nodes) {
		if (!seen.has(node.kindLabel)) seen.set(node.kindLabel, { kind: node.kind, kindLabel: node.kindLabel });
	}
	return [...seen.values()];
}

/** Where a catalogued compound's 3D model is served (`/chemistry/<slug>/structure.sdf`), else null. */
export function structureUrl(node: GraphNode): string | null {
	if (node.kind !== 'compound' || !node.known) return null;
	const match = /^chemistry\/([a-z0-9-]+)$/.exec(node.id);
	return match ? `/chemistry/${match[1]}/structure.sdf` : null;
}

/**
 * The slug of an insect species card when the API linked `url` to one (`/app/insects/<slug>`), else null. The API
 * decides which entries the client has a page for; this only reads the client's own paths back.
 */
export function insectCardSlug(url: string | null | undefined): string | null {
	const match = /^\/app\/insects\/([a-z0-9-]+)$/.exec(url ?? '');
	return match?.[1] ?? null;
}
