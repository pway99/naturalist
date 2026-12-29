<script lang="ts">
	import Home from '#lib/components/home/Home.svelte';
	import { SITE_NAME } from '#lib/site.ts';
	import { resolve } from '$app/paths';
	import type { PageProps } from './$types';

	let { data }: PageProps = $props();
</script>

<svelte:head>
	<title>{SITE_NAME}</title>
</svelte:head>

{#await data.graph}
	<p class="status" aria-live="polite">Drawing the web…</p>
{:then answer}
	{#if answer.kind === 'view'}
		{#key answer.view.focus}
			<Home view={answer.view} />
		{/key}
	{:else if answer.kind === 'not-found'}
		<p class="status">Nothing in the catalog goes by that name. <a href={resolve('/')}>Start from the featured web</a>.</p>
	{:else}
		<p class="status">The web could not be drawn just now. Try again in a moment.</p>
	{/if}
{/await}

<style>
	.status {
		padding: 2rem 0;
	}
</style>
