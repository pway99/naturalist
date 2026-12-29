<script lang="ts">
	import type { RelationshipView } from '#lib/api/index.ts';
	import { HEIGHT, WIDTH, place } from '#lib/web.ts';
	import { prefersReducedMotion } from 'svelte/motion';
	import { kindClass } from './kinds';

	let { view, selected = $bindable() }: { view: RelationshipView; selected: string } = $props();

	const placed = $derived(place(view));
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
	viewBox="0 0 {WIDTH} {HEIGHT}"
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
			<circle r={p.focus ? 34 : 24} />
			<text y={p.focus ? 52 : 42}>{p.node.label}</text>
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
		stroke: var(--line);
		stroke-width: 1.5;
		stroke-dasharray: 6 5;
	}
	.link.active {
		stroke: var(--link);
		stroke-width: 2.5;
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
	.node circle {
		fill: var(--kind-colour);
		stroke: var(--card);
		stroke-width: 3;
	}
	.node.unknown circle {
		fill: var(--page);
		stroke: var(--line);
		stroke-dasharray: 5 4;
	}
	.node.selected circle {
		stroke: var(--ink);
		stroke-width: 4;
	}
	.node:focus-visible {
		outline: none;
	}
	.node:focus-visible circle {
		stroke: var(--focus);
		stroke-width: 5;
	}
	.node text {
		text-anchor: middle;
		font-size: 13px;
		fill: var(--ink);
	}
</style>
