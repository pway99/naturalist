<script lang="ts">
	import type { GraphAnswer, RelationshipView } from '#lib/api/index.ts';
	import Home from '#lib/components/home/Home.svelte';
	import { SITE_NAME } from '#lib/site.ts';
	import type { Stop } from '#lib/trail.ts';
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import type { PageProps } from './$types';

	let { data }: PageProps = $props();

	// The web on the screen stays until the next one is here, so that its circles can move to their new places.
	let view: RelationshipView | undefined = $state.raw();
	// The stops that led to it. It changes with the web, never before: the trail always ends at the organism shown.
	let trail: Stop[] = $state.raw([]);
	// The focus the address asks for and the page could not get, '' when it names none.
	let missed: string | undefined = $state();
	// Why there is no web at all.
	let refusal: Exclude<GraphAnswer['kind'], 'view'> | undefined = $state();

	$effect(() => {
		const { focus, graph } = data;
		const stops = page.state.trail ?? [];
		let late = false;
		refusal = undefined;
		void graph.then((answer) => {
			if (late) return;
			if (answer.kind === 'view') {
				// a new object even for the web on the screen, so that a choice or a failure there is cleared
				view = { ...answer.view };
				trail = stops;
				missed = undefined;
			} else if (view) missed = focus ?? '';
			else refusal = answer.kind;
		});
		return () => {
			late = true;
		};
	});
</script>

<svelte:head>
	<title>{SITE_NAME}</title>
</svelte:head>

{#if view}
	<Home {view} {missed} {trail} />
{:else if refusal === 'not-found'}
	<p class="status">Nothing in the catalog goes by that name. <a href={resolve('/')}>Start from the featured web</a>.</p>
{:else if refusal === 'failed'}
	<p class="status">The web could not be drawn just now. Try again in a moment.</p>
{:else}
	<p class="status" aria-live="polite">Drawing the web…</p>
{/if}

<style>
	.status {
		padding: 2rem 0;
	}
</style>
