import { describe, expect, it } from 'vitest';

const css = import.meta.glob<string>('./app.css', { query: '?raw', import: 'default', eager: true })['./app.css'] ?? '';
const sources = import.meta.glob<string>(['./**/*.svelte', './**/*.ts', '../routes/**/*.svelte', '!./**/*.test.ts', '!./api/**'], {
	query: '?raw',
	import: 'default',
	eager: true
});

/** The values a token has, in file order: a `kind-*` token has one for each kind. */
function values(token: string): string[] {
	return [...css.matchAll(new RegExp(`${token}:\\s*(#[0-9a-f]{6})\\b`, 'g'))].map((match) => match[1] ?? '');
}

function luminance(hex: string): number {
	const [r = 0, g = 0, b = 0] = [1, 3, 5].map((at) => {
		const part = parseInt(hex.slice(at, at + 2), 16) / 255;
		return part <= 0.04045 ? part / 12.92 : ((part + 0.055) / 1.055) ** 2.4;
	});
	return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

function contrast(a: string, b: string): number {
	const [light = 0, dark = 0] = [luminance(a), luminance(b)].sort((x, y) => y - x);
	return (light + 0.05) / (dark + 0.05);
}

const LIGHT = ['--page', '--header', '--card', '--pill-bar', '--apricot', '--green', '--lilac', '--sky', '--rose'];
const PANEL = ['--panel', '--panel-raised'];

const TEXT: [string, string[]][] = [
	['--ink', LIGHT],
	['--ink-soft', LIGHT],
	['--accent-text', ['--page', '--header', '--card', '--apricot']],
	['--link', ['--page', '--card']],
	['--panel-text', PANEL],
	['--panel-soft', PANEL],
	['--amber', PANEL],
	['--ink', ['--amber']],
	['--card', ['--ink', '--ink-soft', '--link']]
];
const SHAPES: [string, string[]][] = [
	['--focus', LIGHT],
	['--line', ['--page', '--card']],
	['--defence', ['--card', '--pill-bar']],
	['--kind-on-panel', ['--panel']],
	['--amber', ['--panel']],
	['--panel-soft', ['--panel']],
	['--dot-\\w+', ['--header', '--card', '--pill-bar']]
];

function weakest(foreground: string, background: string): number {
	const pairs = values(foreground).flatMap((a) => values(background).map((b) => contrast(a, b)));
	expect(pairs.length, `${foreground} and ${background} are both defined`).toBeGreaterThan(0);
	return Math.min(...pairs);
}

describe('the palette', () => {
	it.each(TEXT.flatMap(([text, grounds]) => grounds.map((ground) => [text, ground] as const)))(
		'%s reads on %s at 4.5:1',
		(text, ground) => expect(weakest(text, ground)).toBeGreaterThanOrEqual(4.5)
	);

	it.each(SHAPES.flatMap(([shape, grounds]) => grounds.map((ground) => [shape, ground] as const)))(
		'%s shows on %s at 3:1',
		(shape, ground) => expect(weakest(shape, ground)).toBeGreaterThanOrEqual(3)
	);

	it('keeps a quiet link of the web, --panel-soft at 45%, at 3:1 on the panel', () => {
		const [soft = '', panel = ''] = [values('--panel-soft')[0], values('--panel')[0]];
		const mixed = [1, 3, 5].map((at) => {
			const part = 0.45 * parseInt(soft.slice(at, at + 2), 16) + 0.55 * parseInt(panel.slice(at, at + 2), 16);
			return Math.round(part).toString(16).padStart(2, '0');
		});
		expect(contrast(`#${mixed.join('')}`, panel)).toBeGreaterThanOrEqual(3);
	});

	it('is the only place a colour is written', () => {
		const literal = Object.entries(sources)
			.filter(([, source]) => /#(?:[0-9a-f]{8}|[0-9a-f]{6}|[0-9a-f]{3,4})\b|\b(?:rgb|hsl|oklch)a?\(/i.test(source))
			.map(([file]) => file);
		expect(Object.keys(sources).length).toBeGreaterThan(10);
		expect(literal).toEqual([]);
	});
});
