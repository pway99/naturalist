<script lang="ts">
	import type { RelationshipView } from '#lib/api/index.ts';
	import {
		FRAMES,
		glide,
		LABEL_GAP,
		LINE_HEIGHT,
		labelShift,
		place,
		spotsOf,
		startOf,
		wrapLabel,
		type Shape,
		type Spots
	} from '#lib/web.ts';
	import { tick, untrack } from 'svelte';
	import { cubicInOut } from 'svelte/easing';
	import { prefersReducedMotion, Tween } from 'svelte/motion';
	import { MediaQuery } from 'svelte/reactivity';
	import { kindClass } from './kinds';

	interface Props {
		view: RelationshipView;
		selected: string;
		onchoose: (id: string) => void;
	}

	let { view, selected, onchoose }: Props = $props();

	/** How long the circles take to their new places, in milliseconds. */
	const GLIDE = 500;
	/** How far the selected node's ring stands off its circle. */
	const RING = 4;
	/** From the top of a line of a label to its baseline, in font sizes. */
	const ASCENT = 0.9;

	const phone = new MediaQuery('max-width: 40rem');
	const shape: Shape = $derived(phone.current ? 'tall' : 'wide');
	const frame = $derived(FRAMES[shape]);
	const placed = $derived(place(view, shape));
	const target = $derived(spotsOf(placed, shape));
	const animate = $derived(!prefersReducedMotion.current);

	let svg: SVGSVGElement | undefined = $state();
	const spots = new Tween<Spots>(
		untrack(() => target),
		{ easing: cubicInOut }
	);
	// What the circles were last sent to, so that a turned phone is told from a new web.
	let sentTo = untrack(() => ({ view, target }));

	// Before the page changes: afterwards the browser has dropped the focus of a circle that moved in it.
	$effect.pre(() => {
		const next = { view, target };
		if (next.target === sentTo.target) return;
		const { focus } = next.view;
		const moves = next.view !== sentTo.view && untrack(() => animate);
		const recentred = focus !== sentTo.view.focus;
		sentTo = next;
		// A tween sets out from where it is, so a choice made during a glide turns the circles without a jump.
		void spots.set(
			next.target,
			moves ? { duration: GLIDE, interpolate: (from, to) => glide(from, to, focus) } : { duration: 0 }
		);
		if (recentred && untrack(() => svg)?.contains(document.activeElement)) void focusCentre();
	});

	async function focusCentre() {
		await tick();
		svg?.querySelector<SVGGElement>('.node.centre')?.focus({ preventScroll: true });
	}

	// The nodes of this web, each where it has got to: a new one has a place before the first step of the glide.
	const circles = $derived(
		placed.map((p) => ({ ...p, r: 0, ...startOf(p.node.id, spots.current, target, view.focus) }))
	);
	// Each link between two drawn nodes, and whether it touches the selected one.
	const drawn = $derived.by(() => {
		const at = new Map(circles.map((c) => [c.node.id, c]));
		return view.links.flatMap((link) => {
			const from = at.get(link.from);
			const to = at.get(link.to);
			const active = link.from === selected || link.to === selected;
			return from && to ? [{ key: `${link.from} ${link.label} ${link.to}`, from, to, active }] : [];
		});
	});

	// The second click of a double click may land on a circle that has just arrived under the finger.
	function click(event: MouseEvent, id: string) {
		if (event.detail < 2) onchoose(id);
	}

	function press(event: KeyboardEvent, id: string) {
		if (event.key === 'Enter' || event.key === ' ') {
			event.preventDefault();
			onchoose(id);
		}
	}
</script>

<svg
	bind:this={svg}
	class="web"
	viewBox="0 0 {frame.width} {frame.height}"
	role="group"
	aria-label="Relationship web. The same links are listed as text below it, under “The same links, as a list”."
>
	{#each drawn as { key, from, to, active } (key)}
		<line
			class={['link', { active, animated: animate && active }]}
			x1={from.x}
			y1={from.y}
			x2={to.x}
			y2={to.y}
		/>
	{/each}
	{#each circles as c (c.node.id)}
		<g
			class={['node', kindClass(c.node.kind), { unknown: !c.node.known, selected: c.node.id === selected, centre: c.focus }]}
			transform="translate({c.x} {c.y})"
			role="button"
			tabindex="0"
			aria-label="{c.node.kindLabel}: {c.node.label}{c.node.known ? '' : ', not catalogued yet'}"
			aria-pressed={c.node.id === selected}
			onclick={(event) => click(event, c.node.id)}
			onkeydown={(event) => press(event, c.node.id)}
		>
			{#if c.node.id === selected}
				<circle class="ring" r={c.r + RING} />
			{/if}
			<circle class="dot" r={c.r} />
			<text class={{ focus: c.focus }} y={c.r + LABEL_GAP} font-size={frame.label}>
				{#each wrapLabel(c.node.label) as line, i (i)}
					<tspan x={labelShift(c, shape)} dy="{i === 0 ? ASCENT : LINE_HEIGHT}em">{line}</tspan>
				{/each}
			</text>
		</g>
	{/each}
</svg>

<style>
	.web {
		width: 100%;
		height: auto;
		display: block;
	}
	.link {
		stroke: var(--panel-soft);
		stroke-opacity: 0.45;
		stroke-width: 1;
	}
	.link.active {
		stroke: var(--amber);
		stroke-opacity: 1;
		stroke-width: 2;
		stroke-dasharray: 6 5;
	}
	.link.animated {
		animation: flow 1.2s linear infinite;
	}
	@keyframes flow {
		to {
			stroke-dashoffset: -22;
		}
	}
	.node {
		cursor: pointer;
	}
	/* A browser boxes a clicked svg group by itself. The amber ring marks the choice; the keyboard keeps its focus ring. */
	.node:focus:not(:focus-visible) {
		outline: none;
	}
	.dot {
		fill: var(--kind-on-panel);
	}
	.unknown .dot {
		fill: none;
		stroke: var(--panel-soft);
		stroke-width: 1.5;
		stroke-dasharray: 5 4;
		/* the whole circle is the target, not its outline alone */
		pointer-events: all;
	}
	/* The gap inside the ring is the panel's own colour, so no link shows through it. */
	.ring {
		fill: var(--panel);
		stroke: var(--amber);
		stroke-width: 2;
	}
	.node text {
		text-anchor: middle;
		fill: var(--panel-text);
		/* an outline in the panel's colour: a link passing behind does not cut the letters */
		paint-order: stroke;
		stroke: var(--panel);
		stroke-width: 4px;
		stroke-linejoin: round;
	}
	.node text.focus {
		font-weight: 700;
	}
</style>
