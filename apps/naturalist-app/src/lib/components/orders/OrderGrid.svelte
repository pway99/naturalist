<script lang="ts">
	import type { InsectOrderCard } from '#lib/api/index.ts';
	import { colourAt } from './colours.ts';

	let {
		orders,
		selected,
		onpick
	}: { orders: InsectOrderCard[]; selected: string | undefined; onpick: (slug: string) => void } = $props();

	// View state only: which growth the reader is looking for. The kinds and their words come with the orders.
	let filter: string | null = $state(null);
	const kinds = $derived(
		[...new Map(orders.flatMap((order) => (order.growth ? [[order.growth.kind, order.growth.label]] : [])))].map(
			([kind, label]) => ({ kind, label, count: orders.filter((order) => order.growth?.kind === kind).length })
		)
	);
	const dimmed = (order: InsectOrderCard) => filter !== null && order.growth?.kind !== filter;
</script>

<section class="grid-section" aria-labelledby="orders-heading">
	<div class="head">
		<h2 id="orders-heading">The orders</h2>
		<div class="filter" role="radiogroup" aria-label="How they grow up">
			<button
				type="button"
				role="radio"
				aria-checked={filter === null}
				class={{ active: filter === null }}
				onclick={() => (filter = null)}
			>
				All {orders.length}
			</button>
			{#each kinds as option (option.kind)}
				<button
					type="button"
					role="radio"
					aria-checked={filter === option.kind}
					class={{ active: filter === option.kind }}
					onclick={() => (filter = option.kind)}
				>
					{option.label} ({option.count})
				</button>
			{/each}
		</div>
	</div>
	<ul class="grid">
		{#each orders as order, index (order.slug)}
			<li>
				<button
					type="button"
					class={{ card: true, picked: order.slug === selected, dimmed: dimmed(order) }}
					style:--colour={colourAt(index)}
					aria-pressed={order.slug === selected}
					onclick={() => onpick(order.slug)}
				>
					{#if order.photo}
						<img src={`/photos/${order.photo}/tile`} alt="" />
					{/if}
					<span class="name">{order.commonName ?? order.scientificName}</span>
					<span class="scientific">{order.scientificName}</span>
				</button>
			</li>
		{/each}
	</ul>
</section>

<style>
	.head {
		display: flex;
		flex-wrap: wrap;
		justify-content: space-between;
		align-items: center;
		gap: 0.75rem;
	}
	h2 {
		font-family: var(--display-font);
		font-style: italic;
		font-size: 1.6rem;
		margin: 0;
	}
	.filter {
		display: flex;
		flex-wrap: wrap;
		gap: 0.25rem;
		background: #ebe3cf;
		border-radius: 999px;
		padding: 0.25rem;
	}
	.filter button {
		border: 0;
		border-radius: 999px;
		background: transparent;
		color: #1f2a1d;
		padding: 0.4rem 0.9rem;
		font: inherit;
		font-size: 0.85rem;
		font-weight: 600;
		cursor: pointer;
	}
	.filter button.active {
		background: #1f2a1d;
		color: #fffdf7;
	}
	.grid {
		display: grid;
		grid-template-columns: repeat(auto-fill, minmax(10rem, 1fr));
		gap: 1rem;
		list-style: none;
		margin: 1rem 0 0;
		padding: 0;
	}
	.card {
		display: flex;
		flex-direction: column;
		align-items: flex-start;
		gap: 0.25rem;
		width: 100%;
		min-height: 8rem;
		border: 2px solid transparent;
		border-radius: 14px;
		background: var(--colour);
		color: #1f2a1d;
		padding: 1rem;
		font: inherit;
		text-align: left;
		cursor: pointer;
		transition: opacity 200ms ease-out;
	}
	.card.picked {
		border-color: #1f2a1d;
	}
	.card.dimmed {
		opacity: 0.35;
	}
	.card img {
		width: 2.75rem;
		height: 2.75rem;
		border-radius: 50%;
		object-fit: cover;
		margin-bottom: 0.5rem;
	}
	.name {
		font-family: var(--display-font);
		font-weight: 700;
		font-size: 1.05rem;
	}
	.scientific {
		font-style: italic;
		font-size: 0.85rem;
		color: #3d3a30;
	}
	@media (prefers-reduced-motion: reduce) {
		.card {
			transition: none;
		}
	}
	button:focus-visible {
		outline: 3px solid #c9822b;
		outline-offset: 2px;
	}
</style>
