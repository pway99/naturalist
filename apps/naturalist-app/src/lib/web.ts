import type { GraphLink, GraphNode, RelationshipView } from "#lib/api/index.ts";

/** A node where the web draws it. */
export interface Placed {
    node: GraphNode;
    x: number;
    y: number;
    focus: boolean;
}

export const WIDTH = 640;
export const HEIGHT = 480;
const RING = 170;

/**
 * The focus in the centre and its neighbours on a ring, ordered by kind and then label so the same answer is always
 * drawn the same way. A one-hop neighbourhood needs no layout library.
 */
export function place(view: RelationshipView): Placed[] {
    const focus = view.nodes.find((node) => node.id === view.focus);
    const others = view.nodes
        .filter((node) => node.id !== view.focus)
        .sort(
            (a, b) =>
                a.kindLabel.localeCompare(b.kindLabel) ||
                a.label.localeCompare(b.label),
        );
    const centre = { x: WIDTH / 2, y: HEIGHT / 2 };
    const placed: Placed[] = focus
        ? [{ node: focus, ...centre, focus: true }]
        : [];
    others.forEach((node, index) => {
        const angle = -Math.PI / 2 + (2 * Math.PI * index) / others.length;
        placed.push({
            node,
            x: centre.x + RING * Math.cos(angle),
            y: centre.y + RING * Math.sin(angle),
            focus: false,
        });
    });
    return placed;
}

/** The links between two nodes, either way round. */
export function linksBetween(
    view: RelationshipView,
    a: string,
    b: string,
): GraphLink[] {
    return view.links.filter(
        (link) =>
            (link.from === a && link.to === b) ||
            (link.from === b && link.to === a),
    );
}

/** Every link once, the focus's first, each group in the order the answer gives. */
export function listed(view: RelationshipView): GraphLink[] {
    const touchesFocus = (link: GraphLink) =>
        link.from === view.focus || link.to === view.focus;
    return [
        ...view.links.filter(touchesFocus),
        ...view.links.filter((link) => !touchesFocus(link)),
    ];
}

/** A node's label by id, for a link written as text. */
export function labelOf(view: RelationshipView, id: string): string {
    return view.nodes.find((node) => node.id === id)?.label ?? id;
}

/** The kinds present, once each, in the payload's own words. */
export function kindsIn(
    view: RelationshipView,
): { kind: string | null; kindLabel: string }[] {
    const seen = new Map<string, { kind: string | null; kindLabel: string }>();
    for (const node of view.nodes) {
        if (!seen.has(node.kindLabel))
            seen.set(node.kindLabel, {
                kind: node.kind,
                kindLabel: node.kindLabel,
            });
    }
    return [...seen.values()];
}

/**
 * The slug of an insect species card when the API linked `url` to one (`/app/insects/<slug>`), else null. The API
 * decides which entries the client has a page for; this only reads the client's own paths back.
 */
export function insectCardSlug(url: string | null | undefined): string | null {
    const match = /^\/app\/insects\/([a-z0-9-]+)$/.exec(url ?? "");
    return match?.[1] ?? null;
}
