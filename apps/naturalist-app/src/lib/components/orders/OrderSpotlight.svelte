<script lang="ts">
	import type { InsectOrderCard } from '#lib/api/index.ts';
	import type { Depth } from '#lib/depth.ts';
	import { resolve } from '$app/paths';
	import type { CardColour } from './colours.ts';
	import OrderDrawing from './OrderDrawing.svelte';

	let { order, colour, depth }: { order: InsectOrderCard; colour: CardColour; depth: Depth } = $props();
</script>

<section class="spotlight" aria-labelledby="spotlight-heading" aria-live="polite">
	<div class="picture" style:--colour={colour.card} style:--wing={colour.wing}>
		{#if order.photo}
			<img src={`/photos/${order.photo}/tile`} alt="" />
		{:else}
			<OrderDrawing slug={order.slug} />
		{/if}
	</div>
	<div class="words">
		<span class="eyebrow">Order {order.scientificName}</span>
		<h2 id="spotlight-heading">{order.commonName ?? order.scientificName}</h2>
		{#if !order.commonName}
			<p class="missing">No common name in the catalogue yet.</p>
		{/if}
		<p class="description">{order.description[depth]}</p>
		{#if order.growth}
			<p class="growth">{order.growth.label}: {order.growth.stages.join(', ')}.</p>
		{:else}
			<p class="growth missing">How it grows up is not recorded yet.</p>
		{/if}
		<div class="actions">
			<a class="primary" href={resolve(`/?focus=${encodeURIComponent(order.id)}`)}>See how it connects</a>
		</div>
	</div>
</section>

<style>
	.spotlight {
		display: grid;
		grid-template-columns: 9rem minmax(0, 1fr);
		gap: 2rem;
		align-items: center;
		background: var(--card);
		border: 1px solid var(--rule);
		border-radius: 18px;
		padding: 1.5rem 2rem;
	}
	@media (max-width: 40rem) {
		.spotlight {
			grid-template-columns: 1fr;
		}
	}
	.picture {
		width: 9rem;
		height: 9rem;
		border-radius: 50%;
		overflow: hidden;
		background: var(--colour);
	}
	.picture img {
		width: 100%;
		height: 100%;
		object-fit: cover;
	}
	.picture > :global(svg) {
		width: 100%;
		height: 100%;
		box-sizing: border-box;
		padding: 1.5rem;
	}
	.eyebrow {
		display: inline-block;
		border-radius: 999px;
		background: var(--apricot);
		color: var(--accent-text);
		padding: 0.15rem 0.6rem;
		font-size: 0.75rem;
		font-weight: 600;
		letter-spacing: 0.06em;
		text-transform: uppercase;
	}
	h2 {
		font-family: var(--display-font);
		font-size: 1.9rem;
		line-height: 1.2;
		margin: 0.5rem 0 0.25rem;
	}
	/* The catalogue writes common names in small letters. */
	h2::first-letter {
		text-transform: uppercase;
	}
	.description {
		line-height: 1.55;
		white-space: pre-line;
	}
	.growth {
		display: inline-block;
		background: var(--pill-bar);
		border-radius: 8px;
		padding: 0.35rem 0.75rem;
		margin: 0;
	}
	.missing {
		color: var(--ink-soft);
		font-style: italic;
	}
	.actions {
		margin-top: 1rem;
	}
	.primary {
		display: inline-block;
		background: var(--ink);
		color: var(--card);
		border-radius: 999px;
		padding: 0.5rem 1.1rem;
		font-weight: 600;
		text-decoration: none;
	}
</style>
