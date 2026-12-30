<script lang="ts">
	import type { InsectTrees } from '#lib/api/index.ts';
	import Panel from '#lib/components/shell/Panel.svelte';
	import PillSwitch from '#lib/components/shell/PillSwitch.svelte';
	import { prefersReducedMotion } from 'svelte/motion';
	import CladeRow from './CladeRow.svelte';
	import LineageRow from './LineageRow.svelte';
	import RankRow from './RankRow.svelte';

	let {
		trees,
		title,
		linkCatalogue = false
	}: { trees: InsectTrees; title: string; linkCatalogue?: boolean } = $props();

	// The console's context bar shows three rows, each its own idea; here the reader picks one at a time. Which one is
	// view state.
	const VIEWS = [
		{
			key: 'lineage',
			label: 'Evolutionary lineage',
			about:
				'Every branching point of the tree of life on the way down. Some branches were given a rank (Kingdom, Phylum); the rest are unranked clades, real branching points the ranks have no rung for.'
		},
		{
			key: 'clades',
			label: 'Field-guide clades',
			about:
				'The groups this field guide has written up, on the way down. A clade marked ⓘ comes from the literature and sits between two branches of the tree. Open ▾ to see the narrower clades.'
		},
		{
			key: 'ranks',
			label: 'Linnaean ranks',
			about:
				'The ladder of ranks a classification uses: kingdom, phylum, class, order and down. Open ▾ beside a rank to see the other catalogues at that rank.'
		}
	] as const;
	type View = (typeof VIEWS)[number]['key'];

	const steps: Record<View, number> = $derived({
		lineage: trees.lineage.length,
		clades: trees.clades.length,
		ranks: trees.ranks.length
	});
	const available = $derived(VIEWS.filter((option) => steps[option.key] > 0));
	let chosen: View | null = $state(null);
	// The reader's choice; else the field-guide clades, as the mockup opens; else the first row there is.
	const view: View | undefined = $derived(
		chosen !== null && steps[chosen] > 0
			? chosen
			: (available.find((option) => option.key === 'clades') ?? available[0])?.key
	);
	const animated = $derived(!prefersReducedMotion.current);
</script>

{#if view}
	<Panel label={title}>
		<div class="context-bar">
			<div class="head">
				<h2>{title}</h2>
				<PillSwitch
					legend="How to show the way"
					options={available.map((option) => ({ value: option.key, label: option.label }))}
					value={view}
					onpick={(picked) => (chosen = picked)}
					onPanel
				/>
			</div>
			{#key view}
				{#if view === 'lineage'}
					<LineageRow steps={trees.lineage} {animated} />
				{:else if view === 'clades'}
					<CladeRow steps={trees.clades} gap={trees.gap} {animated} />
				{:else}
					<RankRow steps={trees.ranks} {linkCatalogue} {animated} />
				{/if}
			{/key}
			<p class="about">{VIEWS.find((option) => option.key === view)?.about}</p>
		</div>
	</Panel>
{/if}

<style>
	.head {
		display: flex;
		flex-wrap: wrap;
		justify-content: space-between;
		align-items: center;
		gap: 0.75rem;
	}
	h2 {
		margin: 0;
		font-size: 0.8rem;
		font-weight: 600;
		letter-spacing: 0.12em;
		text-transform: uppercase;
	}
	.about {
		margin: 0.5rem 0 0;
		font-size: 0.85rem;
		color: var(--panel-soft);
	}
	.context-bar :global(.row) {
		display: flex;
		flex-wrap: wrap;
		align-items: flex-end;
		gap: 0.5rem 0.25rem;
		list-style: none;
		margin: 1rem 0 0;
		padding: 0;
	}
	/* The › before a step, its box and its ▾ side by side, each in a column of its own; the rank stands over the box. */
	.context-bar :global(.node) {
		display: grid;
		grid-template-columns: auto auto auto;
		align-items: center;
	}
	.context-bar :global(.node + .node)::before,
	.context-bar :global(.fold + .node)::before {
		content: '›';
		grid-area: 2 / 1;
		padding-right: 0.4rem;
		color: var(--amber);
	}
	.context-bar :global(.rank) {
		grid-area: 1 / 2;
		margin-bottom: 0.2rem;
		font-size: 0.7rem;
		letter-spacing: 0.06em;
		text-transform: uppercase;
		color: var(--panel-soft);
	}
	.context-bar :global(.rank.unranked) {
		font-style: italic;
		text-transform: none;
	}
	.context-bar :global(.box) {
		grid-area: 2 / 2;
		background: var(--panel-raised);
		color: var(--panel-text);
		border-radius: 10px;
		padding: 0.4rem 0.75rem;
		font-family: var(--display-font);
		font-style: italic;
		font-weight: 600;
		text-decoration: none;
	}
	.context-bar :global(.box.current) {
		background: var(--amber);
		color: var(--ink);
	}
	.context-bar :global(a.box) {
		text-decoration: underline;
		text-underline-offset: 3px;
	}
	.context-bar :global(.gap .box) {
		background: transparent;
		border: 1px dashed var(--panel-soft);
		font-style: normal;
	}
	.context-bar :global(.flag) {
		font-style: normal;
		font-size: 0.8rem;
	}
	.context-bar :global(.menu) {
		grid-area: 2 / 3;
	}
	.context-bar :global(.fold button) {
		border: 1px dashed var(--panel-soft);
		border-radius: 10px;
		background: transparent;
		color: var(--panel-text);
		padding: 0.35rem 0.6rem;
		font: inherit;
		cursor: pointer;
	}
	.context-bar :global(.step-in) {
		/* backwards, not both: a step that kept its transform would paint over an open ▾ list of the step before it */
		animation: step-in 260ms ease-out backwards;
		animation-delay: calc(var(--i) * 90ms);
	}
	@keyframes -global-step-in {
		from {
			transform: translateX(-0.5rem);
		}
		to {
			transform: none;
		}
	}
	@media (prefers-reduced-motion: reduce) {
		.context-bar :global(.step-in) {
			animation: none;
		}
	}
</style>
