<script lang="ts">
	import { loadInsectOrders } from '#lib/api/index.ts';
	import Orders from '#lib/components/orders/Orders.svelte';
	import { SITE_NAME } from '#lib/site.ts';
	import { replaceState } from '$app/navigation';
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import type { PageProps } from './$types';

	let { data }: PageProps = $props();

	// The picked order goes in the address, so a refresh or a shared link keeps it.
	function remember(slug: string) {
		replaceState(resolve(`/insects?order=${encodeURIComponent(slug)}`), page.state);
	}
</script>

<svelte:head>
	<title>{SITE_NAME}</title>
</svelte:head>

{#await data.orders}
	<p class="status" aria-live="polite">Gathering the orders…</p>
{:then answer}
	{#if answer.kind === 'orders'}
		<Orders first={answer.view} picked={data.picked} onpick={remember} loadPage={(n) => loadInsectOrders(n)} />
	{:else}
		<p class="status">The orders could not be opened just now. Try again in a moment.</p>
	{/if}
{/await}

<style>
	.status {
		padding: 2rem 0;
	}
</style>
