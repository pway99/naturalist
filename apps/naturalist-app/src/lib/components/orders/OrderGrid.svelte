<script lang="ts">
	import type { InsectOrderCard } from '#lib/api/index.ts';
	import PillSwitch from '#lib/components/shell/PillSwitch.svelte';
	import { colourAt } from './colours.ts';

	let {
		orders,
		selected,
		onpick
	}: { orders: InsectOrderCard[]; selected: string | undefined; onpick: (slug: string) => void } = $props();

	// View state only: which growth the reader is looking for. The kinds and their words come with the orders.
	const ALL = '';
	let filter: string = $state(ALL);
	const kinds = $derived(
		[...new Map(orders.flatMap((order) => (order.growth ? [[order.growth.kind, order.growth.label]] : [])))].map(
			([kind, label]) => ({ kind, label, count: orders.filter((order) => order.growth?.kind === kind).length })
		)
	);
	const dimmed = (order: InsectOrderCard) => filter !== ALL && order.growth?.kind !== filter;
</script>

<section class="grid-section" aria-labelledby="orders-heading">
	<div class="head">
		<h2 id="orders-heading">The orders</h2>
		<PillSwitch
			legend="How they grow up"
			options={[
				{ value: ALL, label: `All ${orders.length}` },
				...kinds.map(({ kind, label, count }) => ({ value: kind, label: `${label} (${count})` }))
			]}
			value={filter}
			onpick={(kind) => (filter = kind)}
		/>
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
		color: var(--ink);
		padding: 1rem;
		font: inherit;
		text-align: left;
		cursor: pointer;
		transition: opacity 200ms ease-out;
	}
	.card.picked {
		border-color: var(--ink);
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
		color: var(--ink-soft);
	}
	@media (prefers-reduced-motion: reduce) {
		.card {
			transition: none;
		}
	}
</style>
