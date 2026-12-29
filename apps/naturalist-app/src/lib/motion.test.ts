import { expect, it } from 'vitest';

const sources = import.meta.glob<string>(['./**/*.svelte', './**/*.css', '../routes/**/*.svelte'], {
	query: '?raw',
	import: 'default',
	eager: true
});

it('never hides anything in a keyframe: an animation does not decide whether content can be read', () => {
	const frames = Object.entries(sources).flatMap(([file, source]) =>
		[...source.matchAll(/@keyframes[^{]*\{(?:[^{}]*\{[^{}]*\})*[^{}]*\}/g)].map((match) => ({ file, frame: match[0] }))
	);
	expect(frames.length).toBeGreaterThan(0);
	const hiding = frames.filter(({ frame }) => /opacity:\s*0*\.?0*\s*[;}]|visibility:\s*hidden|display:\s*none/.test(frame));
	expect(hiding).toEqual([]);
});
