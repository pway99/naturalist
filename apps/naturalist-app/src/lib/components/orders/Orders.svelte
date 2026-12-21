<script lang="ts">
	import type { InsectOrderCard, InsectOrdersView, OrdersAnswer } from '#lib/api/index.ts';
	import ContextBar from '#lib/components/trees/ContextBar.svelte';
	import OrderGrid from './OrderGrid.svelte';
	import OrderSpotlight from './OrderSpotlight.svelte';
	import { colourAt } from './colours.ts';

	let {
		first,
		picked,
		onpick,
		loadPage
	}: {
		first: InsectOrdersView;
		picked: string | null;
		onpick: (slug: string) => void;
		loadPage: (page: number) => Promise<OrdersAnswer>;
	} = $props();

	// View state only: the pages loaded so far, and which order is picked.
	let more: InsectOrderCard[] = $state([]);
	let lastPage = $state<{ pageNumber: number; hasMore: boolean } | null>(null);
	let loading = $state(false);
	let failed = $state(false);
	let chosen: string | null = $state(null);

	const orders = $derived([...first.orders, ...more]);
	const hasMore = $derived(lastPage ? lastPage.hasMore : first.hasMore);
	const selectedSlug = $derived(chosen ?? picked ?? orders[0]?.slug);
	const selectedIndex = $derived(orders.findIndex((order) => order.slug === selectedSlug));
	const selected = $derived(selectedIndex >= 0 ? orders[selectedIndex] : orders[0]);

	function pick(slug: string) {
		chosen = slug;
		onpick(slug);
	}

	async function loadMore() {
		loading = true;
		failed = false;
		const answer = await loadPage((lastPage ? lastPage.pageNumber : first.pageNumber) + 1);
		if (answer.kind === 'orders') {
			more = [...more, ...answer.view.orders];
			lastPage = { pageNumber: answer.view.pageNumber, hasMore: answer.view.hasMore };
		} else {
			failed = true;
		}
		loading = false;
	}
</script>

<svelte:head>
	<title>Insect orders · The amateur Naturalist</title>
</svelte:head>

<article class="orders">
	<header>
		<span class="eyebrow">Class Insecta</span>
		<h1>Insect orders</h1>
		<p class="lead">The big families of six-legged animals in our catalogue. Pick one to meet it.</p>
	</header>

	<ContextBar trees={first.trees} title="How do we get to insects?" />

	{#if selected}
		<OrderSpotlight order={selected} colour={colourAt(Math.max(selectedIndex, 0))} />
	{/if}

	<OrderGrid {orders} selected={selected?.slug} onpick={pick} />

	{#if hasMore}
		<button type="button" class="more" disabled={loading} onclick={loadMore}>
			{loading ? 'Loading…' : 'More orders'}
		</button>
	{/if}
	{#if failed}
		<p class="status" role="status">More orders could not be loaded just now. Try again in a moment.</p>
	{/if}
</article>

<style>
	.orders {
		display: flex;
		flex-direction: column;
		gap: 1.75rem;
	}
	.eyebrow {
		font-size: 0.8rem;
		font-weight: 600;
		letter-spacing: 0.12em;
		text-transform: uppercase;
		color: #8a4b12;
	}
	h1 {
		font-family: var(--display-font);
		font-style: italic;
		font-size: 2.75rem;
		margin: 0.25rem 0;
	}
	.lead {
		max-width: 36rem;
		margin: 0;
		line-height: 1.5;
	}
	.more {
		align-self: center;
		border: 1px solid #1f2a1d;
		border-radius: 999px;
		background: #fffdf7;
		color: #1f2a1d;
		padding: 0.5rem 1.25rem;
		font: inherit;
		cursor: pointer;
	}
	.more:focus-visible {
		outline: 3px solid #c9822b;
		outline-offset: 2px;
	}
</style>
