import { describe, expect, it } from 'vitest';
import type { RelationshipView } from '#lib/api/index.ts';
import { battusWeb } from '#lib/api/fixtures/battus-web.ts';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import { vanessaWeb } from '#lib/api/fixtures/vanessa-web.ts';
import { FRAMES, glide, LABEL_GAP, LINE_HEIGHT, labelShift, place, spotsOf, wrapLabel, type Shape } from './web';

interface Box {
	name: string;
	left: number;
	right: number;
	top: number;
	bottom: number;
}

/** What a reader would see collide, by name: labels are boxed at half their font size a character. */
function collisions(view: RelationshipView, shape: Shape): string[] {
	const frame = FRAMES[shape];
	const placed = place(view, shape);
	const boxes: Box[] = placed.map((p) => {
		const { node, y, focus } = p;
		const x = p.x + labelShift(p, shape);
		const lines = wrapLabel(node.label);
		const width = Math.max(...lines.map((line) => line.length)) * frame.label * 0.5;
		const top = y + (focus ? frame.focus : frame.node) + LABEL_GAP;
		return {
			name: node.label,
			left: x - width / 2,
			right: x + width / 2,
			top,
			bottom: top + lines.length * LINE_HEIGHT * frame.label
		};
	});
	const found: string[] = [];
	boxes.forEach((a, i) => {
		if (a.left < 0 || a.right > frame.width || a.top < 0 || a.bottom > frame.height) {
			found.push(`${a.name} leaves the canvas`);
		}
		for (const b of boxes.slice(i + 1)) {
			if (a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom) {
				found.push(`${a.name} meets ${b.name}`);
			}
		}
		placed.forEach(({ node, x, y, focus }, j) => {
			if (i === j) return;
			const dx = x - Math.min(Math.max(x, a.left), a.right);
			const dy = y - Math.min(Math.max(y, a.top), a.bottom);
			if (Math.hypot(dx, dy) < (focus ? frame.focus : frame.node)) found.push(`${a.name} covers ${node.label}`);
		});
	});
	return found;
}

describe('place', () => {
	it.each(['wide', 'tall'] as const)('%s: no label meets another label or a node, or leaves the canvas', (shape) => {
		for (const view of [battusWeb, vanessaWeb]) expect(collisions(view, shape)).toEqual([]);
	});

	it('places a focus alone in the centre', () => {
		const alone = { ...battusWeb, nodes: battusWeb.nodes.slice(0, 1), links: [] };
		expect(place(alone, 'wide')).toEqual([{ node: battusWeb.nodes[0], x: 320, y: 226, focus: true }]);
	});

	it.each(['wide', 'tall'] as const)('%s: a very long word stays inside the canvas', (shape) => {
		const [focus, ...others] = battusWeb.nodes;
		if (!focus) throw new Error('the fixture lost its focus');
		const longNames = { ...battusWeb, nodes: [focus, ...others.map((node) => ({ ...node, label: 'Pseudotsugamenziesii' }))] };
		expect(collisions(longNames, shape).filter((found) => found.includes('leaves'))).toEqual([]);
	});

	it('leaves the labels of the recorded webs under their circles', () => {
		for (const p of place(battusWeb, 'wide')) expect(labelShift(p, 'wide')).toBe(0);
	});
});

describe('wrapLabel', () => {
	it('wraps at spaces, to 14 characters', () => {
		expect(wrapLabel('Dichelostemma capitatum')).toEqual(['Dichelostemma', 'capitatum']);
		expect(wrapLabel('Radish')).toEqual(['Radish']);
		expect(wrapLabel("California Dutchman's pipe")).toEqual(['California', "Dutchman's", 'pipe']);
	});

	it('keeps a long word whole', () => expect(wrapLabel('Pseudotsugamenziesii')).toEqual(['Pseudotsugamenziesii']));
});

describe('glide', () => {
	const VINE = 'plants/aristolochia-californica';
	const from = spotsOf(place(battusWeb, 'wide'), 'wide');
	const to = spotsOf(place(pipevine, 'wide'), 'wide');

	it('starts each node where it was, a new one inside the chosen node, and drops the rest', () => {
		const vine = from.get(VINE);
		if (!vine) throw new Error('the fixture lost the vine');
		const start = glide(from, to, VINE)(0);
		expect(start.get(VINE)).toEqual(vine);
		expect(start.get('insects/battus-philenor')).toEqual({ x: 320, y: 226, r: 32 });
		expect(start.get('plants/pipevine-larval-monitoring')).toEqual({ x: vine.x, y: vine.y, r: 0 });
		expect([...start.keys()].sort()).toEqual(pipevine.nodes.map((n) => n.id).sort());
	});

	it('ends exactly where the new web is placed', () => expect(glide(from, to, VINE)(1)).toEqual(to));

	it('starts a node in its own place when the new centre was not drawn before', () => {
		const elsewhere = new Map([['insects/apis-mellifera', { x: 1, y: 2, r: 3 }]]);
		expect(glide(elsewhere, to, VINE)(0)).toEqual(to);
	});
});
