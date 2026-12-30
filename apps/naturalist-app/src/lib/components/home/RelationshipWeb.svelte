<script lang="ts">
	import type { RelationshipView } from '#lib/api/index.ts';
	import { FRAMES, LABEL_GAP, LINE_HEIGHT, labelShift, place, wrapLabel, type Placed, type Shape } from '#lib/web.ts';
	import { prefersReducedMotion } from 'svelte/motion';
	import { MediaQuery } from 'svelte/reactivity';
	import { kindClass } from './kinds';

	let { view, selected = $bindable() }: { view: RelationshipView; selected: string } = $props();

	/** How far the selected node's ring stands off its circle. */
	const RING = 4;
	/** From the top of a line of a label to its baseline, in font sizes. */
	const ASCENT = 0.9;

	const phone = new MediaQuery('max-width: 40rem');
	const shape: Shape = $derived(phone.current ? 'tall' : 'wide');
	const frame = $derived(FRAMES[shape]);
	const placed = $derived(place(view, shape));
	const radius = (p: Placed) => (p.focus ? frame.focus : frame.node);
	const animate = $derived(!prefersReducedMotion.current);
	// Each link between two drawn nodes, and whether it touches the selected one.
	const drawn = $derived.by(() => {
		const at = new Map(placed.map((p) => [p.node.id, p]));
		return view.links.flatMap((link) => {
			const from = at.get(link.from);
			const to = at.get(link.to);
			const active = link.from === selected || link.to === selected;
			return from && to ? [{ key: `${link.from} ${link.label} ${link.to}`, from, to, active }] : [];
		});
	});

	function select(event: KeyboardEvent, id: string) {
		if (event.key === 'Enter' || event.key === ' ') {
			event.preventDefault();
			selected = id;
		}
	}
</script>

<svg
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
	{#each placed as p (p.node.id)}
		<g
			class={['node', kindClass(p.node.kind), { unknown: !p.node.known, selected: p.node.id === selected }]}
			transform="translate({p.x} {p.y})"
			role="button"
			tabindex="0"
			aria-label="{p.node.kindLabel}: {p.node.label}{p.node.known ? '' : ', not catalogued yet'}"
			aria-pressed={p.node.id === selected}
			onclick={() => (selected = p.node.id)}
			onkeydown={(event) => select(event, p.node.id)}
		>
			{#if p.node.id === selected}
				<circle class="ring" r={radius(p) + RING} />
			{/if}
			<circle class="dot" r={radius(p)} />
			<text class={{ focus: p.focus }} y={radius(p) + LABEL_GAP} font-size={frame.label}>
				{#each wrapLabel(p.node.label) as line, i (i)}
					<tspan x={labelShift(p, shape)} dy="{i === 0 ? ASCENT : LINE_HEIGHT}em">{line}</tspan>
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
