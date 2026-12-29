<script lang="ts">
	import SpeciesCard from '#lib/components/species/SpeciesCard.svelte';
	import { SITE_NAME } from '#lib/site.ts';
	import { resolve } from '$app/paths';
	import type { PageProps } from './$types';

	let { data }: PageProps = $props();
</script>

<svelte:head>
	<title>{SITE_NAME}</title>
</svelte:head>

{#await data.species}
	<p class="status" aria-live="polite">Opening the card…</p>
{:then answer}
	{#if answer.kind === 'card'}
		{#key answer.card.id}
			<SpeciesCard card={answer.card} />
		{/key}
	{:else if answer.kind === 'not-found'}
		<p class="status">No insect in the catalog goes by that name. <a href={resolve('/')}>Back to the web</a>.</p>
	{:else}
		<p class="status">The card could not be opened just now. Try again in a moment.</p>
	{/if}
{/await}

<style>
	.status {
		padding: 2rem 0;
	}
</style>
