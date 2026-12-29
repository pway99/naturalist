<script lang="ts">
	import type { InsectCardStage, InsectSpeciesView } from '#lib/api/index.ts';
	import PillSwitch from '#lib/components/shell/PillSwitch.svelte';
	import type { Depth } from '#lib/depth.ts';
	import { resolve } from '$app/paths';

	let {
		stages,
		defence,
		depth
	}: { stages: InsectCardStage[]; defence: InsectSpeciesView['defence']; depth: Depth } = $props();

	// View state only: which stage is open. The first defended stage, else the first.
	// svelte-ignore state_referenced_locally
	let open = $state(stages.find((s) => s.defence)?.kind ?? stages[0]?.kind);
	const stage = $derived(stages.find((s) => s.kind === open));
</script>

<section class="armour" aria-labelledby="armour-heading">
	<h2 id="armour-heading">{defence ? 'Armour at every stage' : 'Life stages'}</h2>
	<PillSwitch
		legend="Life stage"
		options={stages.map((s) => ({ value: s.kind, label: s.label, marked: !!s.defence }))}
		value={open}
		onpick={(kind) => (open = kind)}
	/>
	{#if stage}
		<div class="stage" role="group" aria-label={stage.label}>
			{#if stage.defence}
				<p class="note"><strong>{stage.defence.role}.</strong> {stage.defence.note}</p>
				{#if stage.defence.compounds.length > 0}
					<p class="compounds">
						Carries
						{#each stage.defence.compounds as c, i (c.id)}
							<a href={resolve(`/?focus=${encodeURIComponent(c.id)}`)}>{c.label}</a>{i < stage.defence.compounds.length - 1 ? ', ' : '.'}
						{/each}
					</p>
				{/if}
			{/if}
			<p class="description">{stage.description[depth]}</p>
		</div>
	{/if}
	{#if defence?.sourceCompounds}
		<p class="source">Source compounds: {defence.sourceCompounds}</p>
	{/if}
</section>

<style>
	h2 {
		font-family: var(--display-font);
		font-size: 1.25rem;
		margin: 0 0 0.5rem;
	}
	.note {
		border-left: 4px solid var(--defence);
		background: var(--defence-soft);
		padding: 0.6rem 0.8rem;
		margin: 0.75rem 0 0;
		line-height: 1.5;
	}
	.description {
		line-height: 1.55;
		white-space: pre-line;
	}
	.source {
		color: var(--ink-soft);
		font-size: 0.9rem;
	}
</style>
