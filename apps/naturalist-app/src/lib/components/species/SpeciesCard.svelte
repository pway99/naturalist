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
	// Whether anything goes beside the armour: with nothing, it takes the full width.
	const hasFacts = $derived(card.nectarSources.length > 0 || card.fieldMarks.length > 0 || card.broods !== null);
</script>

<svelte:head>
	<title>{pageTitle(card.commonName)}</title>
</svelte:head>

<article class="species">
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

	<ContextBar trees={card.trees} title="Where it sits in the tree of life" linkCatalogue />

	{#if card.stages.length > 0 || hasFacts}
		<div class={{ details: true, beside: card.stages.length > 0 && hasFacts }}>
			{#if card.stages.length > 0}
				<StageArmour stages={card.stages} defence={card.defence} {depth} />
			{/if}
			{#if hasFacts}
				<div class="facts">
					{#if card.nectarSources.length > 0}
						<section class="drink" aria-labelledby="nectar-heading">
							<h2 id="nectar-heading">Where the adults drink</h2>
							<ul class="plants">
								{#each card.nectarSources as plant (plant.id)}
									<li><a href={resolve(`/?focus=${encodeURIComponent(plant.id)}`)}><i>{plant.label}</i></a></li>
								{/each}
							</ul>
						</section>
					{/if}

					{#if card.fieldMarks.length > 0}
						<section class="field-marks" aria-labelledby="marks-heading">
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
						<section class="broods" aria-labelledby="broods-heading">
							<h2 id="broods-heading">Broods: {card.broods.pattern.toLowerCase()}</h2>
							{#if card.broods.notes}
								<p>{card.broods.notes}</p>
							{/if}
						</section>
					{/if}
				</div>
			{/if}
		</div>
	{/if}
</article>

<style>
	.species {
		display: flex;
		flex-direction: column;
		gap: 1.25rem;
	}
	.top,
	.details {
		display: grid;
		grid-template-columns: minmax(0, 1fr);
		gap: 1rem;
	}
	@media (min-width: 52rem) {
		.top {
			grid-template-columns: repeat(2, minmax(0, 1fr));
		}
		.details.beside {
			grid-template-columns: minmax(0, 3fr) minmax(0, 2fr);
		}
	}
	.heading {
		background: var(--card);
		border: 1px solid var(--rule);
		border-radius: 18px;
		padding: 1.25rem;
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
		letter-spacing: 0.06em;
		color: var(--ink-soft);
		background: var(--kind-soft, var(--pill-bar));
	}
	.chip.guild {
		background: var(--lilac);
	}
	.chip.beneficial {
		background: var(--green);
	}
	h1 {
		font-family: var(--display-font);
		font-style: italic;
		font-size: clamp(2rem, 5vw, 2.75rem);
		line-height: 1.15;
		margin: 0.75rem 0 0;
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
		border: 1px dashed var(--line);
		border-radius: 12px;
		padding: 0.75rem 1rem;
	}
	.sighting h2 {
		font-family: inherit;
		font-size: 1rem;
		margin-bottom: 0.1rem;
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
		background: var(--ink);
		color: var(--card);
		border-radius: 999px;
		padding: 0.5rem 1.1rem;
		font-weight: 600;
		text-decoration: none;
	}
	.facts {
		display: flex;
		flex-direction: column;
		gap: 1rem;
	}
	.facts section {
		border-radius: 18px;
		padding: 1.1rem 1.25rem;
		line-height: 1.5;
	}
	.facts p {
		margin: 0;
	}
	.drink {
		background: var(--green);
	}
	.field-marks {
		background: var(--apricot);
	}
	.broods {
		background: var(--lilac);
	}
	.plants {
		display: flex;
		flex-wrap: wrap;
		gap: 0.5rem;
		list-style: none;
		margin: 0;
		padding: 0;
	}
	.plants a {
		display: inline-block;
		border-radius: 999px;
		background: var(--card);
		color: var(--ink);
		padding: 0.25rem 0.8rem;
		text-decoration: none;
	}
	.plants a:hover {
		text-decoration: underline;
	}
	.marks {
		margin: 0;
		padding-left: 1.25rem;
	}
</style>
