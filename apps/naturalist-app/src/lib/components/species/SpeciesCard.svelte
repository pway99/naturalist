<script lang="ts">
	import type { InsectSpeciesView } from '#lib/api/index.ts';
	import DepthPills from '#lib/components/home/DepthPills.svelte';
	import { kindClass } from '#lib/components/home/kinds.ts';
	import ContextBar from '#lib/components/trees/ContextBar.svelte';
	import { DEFAULT_DEPTH, type Depth } from '#lib/depth.ts';
	import { pageTitle } from '#lib/site.ts';
	import { resolve } from '$app/paths';
	import PhotoViewer from './PhotoViewer.svelte';
	import StageArmour from './StageArmour.svelte';

	let { card }: { card: InsectSpeciesView } = $props();

	// View state only (ADR-030 D3): how deep to read.
	let depth: Depth = $state(DEFAULT_DEPTH);
</script>

<svelte:head>
	<title>{pageTitle(card.commonName)}</title>
</svelte:head>

<article class="species">
	<ContextBar trees={card.trees} title="Where it sits in the tree of life" linkCatalogue />

	<div class="top">
		<PhotoViewer photos={card.photos} total={card.photoCount} name={card.commonName} />

		<div class="heading">
			<div class="chips">
				<span class="chip {kindClass('insect')}">{card.kindLabel}</span>
				{#each card.guilds as guild (guild)}
					<span class="chip guild">{guild}</span>
				{/each}
				{#if card.beneficial}
					<span class="chip beneficial">Beneficial</span>
				{/if}
				{#if card.viewer.collected}
					<span class="chip collected">In your collection</span>
				{/if}
			</div>
			<h1>{card.commonName}</h1>
			<p class="scientific"><i>{card.scientificName}</i></p>
			<DepthPills bind:depth />
			<p class="description">{card.description[depth]}</p>
			{#if card.sightingNote}
				<aside class="sighting">
					<h2>Sighting note</h2>
					<p>{card.sightingNote}</p>
				</aside>
			{/if}
			<div class="actions">
				<a class="primary" href={resolve(`/?focus=${encodeURIComponent(card.id)}`)}>See how it connects</a>
			</div>
		</div>
	</div>

	{#if card.stages.length > 0}
		<StageArmour stages={card.stages} defence={card.defence} {depth} />
	{/if}

	{#if card.nectarSources.length > 0}
		<section aria-labelledby="nectar-heading">
			<h2 id="nectar-heading">Where the adults drink</h2>
			<ul class="plants">
				{#each card.nectarSources as plant (plant.id)}
					<li><a href={resolve(`/?focus=${encodeURIComponent(plant.id)}`)}><i>{plant.label}</i></a></li>
				{/each}
			</ul>
		</section>
	{/if}

	{#if card.fieldMarks.length > 0}
		<section aria-labelledby="marks-heading">
			<h2 id="marks-heading">Field marks</h2>
			{#each card.fieldMarks as group (group.label)}
				<h3>{group.rank}: <i>{group.label}</i></h3>
				<ul class="marks">
					{#each group.marks as mark (mark)}
						<li>{mark}</li>
					{/each}
				</ul>
			{/each}
		</section>
	{/if}

	{#if card.broods}
		<section aria-labelledby="broods-heading">
			<h2 id="broods-heading">Broods: {card.broods.pattern.toLowerCase()}</h2>
			{#if card.broods.notes}
				<p>{card.broods.notes}</p>
			{/if}
		</section>
	{/if}
</article>

<style>
	.species {
		display: flex;
		flex-direction: column;
		gap: 1.5rem;
		padding-bottom: 2rem;
	}
	.top {
		display: grid;
		grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
		gap: 2rem;
		align-items: start;
	}
	@media (max-width: 52rem) {
		.top {
			grid-template-columns: 1fr;
		}
	}
	.chips {
		display: flex;
		flex-wrap: wrap;
		gap: 0.4rem;
	}
	.chip {
		border-radius: 999px;
		padding: 0.15rem 0.6rem;
		font-size: 0.75rem;
		font-weight: 600;
		text-transform: uppercase;
		letter-spacing: 0.04em;
		color: var(--card);
		background: var(--ink-soft);
	}
	.chip.kind-insect {
		background: var(--kind-colour-dark);
	}
	.chip.guild {
		background: var(--link);
	}
	.chip.beneficial {
		background: var(--link);
	}
	.chip.collected {
		background: var(--collected);
	}
	h1 {
		font-family: var(--display-font);
		margin: 0.5rem 0 0;
	}
	h2 {
		font-family: var(--display-font);
		font-size: 1.25rem;
		margin: 0 0 0.5rem;
	}
	h3 {
		font-size: 1rem;
		margin: 0.5rem 0 0.25rem;
	}
	.scientific {
		margin: 0.25rem 0 1rem;
		color: var(--ink-soft);
	}
	.description {
		line-height: 1.55;
		white-space: pre-line;
	}
	.sighting {
		border: 1px solid var(--rule);
		background: var(--card);
		border-radius: 12px;
		padding: 0.75rem 1rem;
	}
	.sighting h2 {
		font-size: 1rem;
	}
	.sighting p {
		margin: 0;
		line-height: 1.5;
	}
	.actions {
		margin-top: 1rem;
	}
	.primary {
		display: inline-block;
		background: var(--link);
		color: var(--card);
		border-radius: 8px;
		padding: 0.5rem 1rem;
		text-decoration: none;
	}
	.plants {
		display: flex;
		flex-wrap: wrap;
		gap: 0.5rem;
		list-style: none;
		margin: 0;
		padding: 0;
	}
	.plants li {
		margin: 0;
	}
	.plants a {
		display: inline-block;
		border: 1px solid var(--line);
		border-radius: 999px;
		padding: 0.25rem 0.8rem;
		color: var(--ink);
		text-decoration: none;
	}
	.marks {
		margin: 0;
		padding-left: 1.25rem;
	}
</style>
