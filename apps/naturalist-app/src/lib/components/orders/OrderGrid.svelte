<script lang="ts">
	import type { InsectOrderCard } from '#lib/api/index.ts';
	import PillSwitch from '#lib/components/shell/PillSwitch.svelte';
	import { colourAt } from './colours.ts';
	import OrderDrawing from './OrderDrawing.svelte';

	let {
		orders,
		complete,
		selected,
		onpick
	}: {
		orders: InsectOrderCard[];
		/** Whether these are all the orders there are, so they can be counted. */
		complete: boolean;
		selected: string | undefined;
		onpick: (slug: string) => void;
	} = $props();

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
		<h2 id="orders-heading">{complete ? `All ${orders.length} orders` : 'The orders'}</h2>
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
					style:--colour={colourAt(index).card}
					style:--wing={colourAt(index).wing}
					aria-pressed={order.slug === selected}
					onclick={() => onpick(order.slug)}
				>
					<span class="drawing"><OrderDrawing slug={order.slug} /></span>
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
		grid-template-columns: repeat(auto-fill, minmax(9rem, 1fr));
		gap: 1rem;
		list-style: none;
		margin: 1rem 0 0;
		padding: 0;
	}
	@media (min-width: 64rem) {
		.grid {
			grid-template-columns: repeat(5, minmax(0, 1fr));
		}
	}
	.card {
		display: flex;
		flex-direction: column;
		align-items: flex-start;
		gap: 0.25rem;
		width: 100%;
		height: 100%;
		min-height: 8rem;
		border: 0;
		border-radius: 18px;
		background: var(--colour);
		color: var(--ink);
		padding: 1rem;
		font: inherit;
		text-align: left;
		cursor: pointer;
		transition: background-color 200ms ease-out;
	}
	.card.picked {
		box-shadow:
			0 0 0 3px var(--page),
			0 0 0 5px var(--ink);
	}
	.card.picked:focus-visible {
		outline-offset: 6px;
	}
	/* Its words stay at full strength: a dimmed card can still be read and picked. */
	.card.dimmed {
		background: var(--pill-bar);
	}
	.card.dimmed .drawing {
		opacity: 0.35;
	}
	.drawing {
		margin-bottom: 0.25rem;
		transition: opacity 200ms ease-out;
	}
	.name {
		font-family: var(--display-font);
		font-weight: 700;
		font-size: 1.05rem;
		line-height: 1.25;
	}
	/* The catalogue writes common names in small letters. */
	.name::first-letter {
		text-transform: uppercase;
	}
	.scientific {
		font-style: italic;
		font-size: 0.85rem;
		color: var(--ink-soft);
	}
	/* High contrast drops shadows, the picked card's ring among them. */
	@media (forced-colors: active) {
		.card.picked {
			border: 2px solid Highlight;
		}
	}
	@media (prefers-reduced-motion: reduce) {
		.card,
		.drawing {
			transition: none;
		}
	}
</style>
