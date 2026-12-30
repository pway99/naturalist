<script lang="ts">
	import type { GraphNode, RelationshipView } from '#lib/api/index.ts';
	import type { Depth } from '#lib/depth.ts';
	import { insectCardSlug, labelOf, linksBetween, structureUrl } from '#lib/web.ts';
	import { resolve } from '$app/paths';
	import { kindClass } from './kinds';
	import MoleculeModel from './MoleculeModel.svelte';

	let { view, node, depth }: { view: RelationshipView; node: GraphNode; depth: Depth } = $props();

	const isFocus = $derived(node.id === view.focus);
	const links = $derived(isFocus ? [] : linksBetween(view, view.focus, node.id));
	const cardSlug = $derived(insectCardSlug(node.url));
	const model = $derived(structureUrl(node));
</script>

<article class="card">
	<span class="chip {kindClass(node.kind)}">{node.kindLabel}</span>
	<h2>{node.label}</h2>
	{#if node.scientificName}
		<p class="scientific"><i>{node.scientificName}</i></p>
	{/if}

	{#if node.photo}
		<!-- A new element for each photo: the last one's picture never stands under the next one's name. -->
		{#key node.photo}
			<img class="photo" src={`/photos/${node.photo}/tile`} alt={node.label} />
		{/key}
	{/if}
	{#if model}
		<MoleculeModel url={model} label={node.label} />
	{/if}

	{#if !node.known}
		<p class="unknown">Not catalogued yet.</p>
	{:else if node.description}
		<p class="description">{node.description[depth]}</p>
	{/if}
	{#if !isFocus && !node.focusable}
		<p class="unknown">This one has no web of its own.</p>
	{/if}

	{#each links as link (`${link.from} ${link.label} ${link.to}`)}
		<section class="relation">
			<h3>{labelOf(view, link.from)} {link.label} {labelOf(view, link.to)}</h3>
			{#if link.why}
				<p>{link.why[depth]}</p>
			{/if}
			{#if link.inherited}
				<p class="inherited">Inherited from {link.inherited}.</p>
			{/if}
		</section>
	{/each}

	<div class="actions">
		{#if !isFocus && node.focusable}
			<!-- Not preloaded: a refusal kept from a passing pointer would be handed to the next try. -->
			<a href={resolve(`/?focus=${encodeURIComponent(node.id)}`)} data-sveltekit-preload-data="false">Follow this thread</a>
		{/if}
		{#if cardSlug}
			<!-- A page of this client: opened in place. -->
			<a href={resolve('/insects/[slug]', { slug: cardSlug })}>Open the card</a>
		{:else if node.url}
			<!-- A console page, outside the client: a full page load. -->
			<a href={node.url} rel="external">Open the full page</a>
		{/if}
	</div>
</article>

<style>
	.card {
		background: var(--card);
		border: 1px solid var(--rule);
		display: flex;
		flex-direction: column;
		border-radius: 18px;
		padding: 1.25rem;
	}
	.chip {
		align-self: flex-start;
		border-radius: 999px;
		padding: 0.15rem 0.6rem;
		font-size: 0.75rem;
		font-weight: 600;
		letter-spacing: 0.06em;
		text-transform: uppercase;
		color: var(--ink-soft);
		background: var(--kind-soft);
	}
	h2 {
		font-family: var(--display-font);
		font-size: 1.6rem;
		line-height: 1.2;
		margin: 0.5rem 0 0;
	}
	.scientific {
		margin: 0.25rem 0 0;
		color: var(--ink-soft);
	}
	.photo {
		display: block;
		width: 100%;
		max-width: 22rem;
		height: 9rem;
		margin-top: 0.75rem;
		object-fit: cover;
		border-radius: 8px;
	}
	.description,
	.relation p {
		line-height: 1.55;
		white-space: pre-line;
	}
	.relation h3 {
		font-size: 1rem;
		margin: 1rem 0 0.25rem;
	}
	.inherited,
	.unknown {
		font-style: italic;
		color: var(--ink-soft);
	}
	.actions {
		display: flex;
		flex-wrap: wrap;
		gap: 0.6rem;
		/* at the foot of the card, however short its words */
		margin-top: auto;
		padding-top: 1rem;
	}
	.actions a {
		border: 1px solid var(--ink);
		border-radius: 999px;
		color: var(--ink);
		padding: 0.45rem 1rem;
		font-weight: 600;
		text-decoration: none;
	}
	.actions a:first-child {
		background: var(--ink);
		color: var(--card);
	}
</style>
