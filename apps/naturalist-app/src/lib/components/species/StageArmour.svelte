<script lang="ts">
	import type { InsectCardStage, InsectSpeciesView } from '#lib/api/index.ts';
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
	<div class="pills" role="tablist" aria-label="Life stages">
		{#each stages as s (s.kind)}
			<button
				type="button"
				role="tab"
				aria-selected={s.kind === open}
				class={{ active: s.kind === open, defended: !!s.defence }}
				onclick={() => (open = s.kind)}>{s.label}</button
			>
		{/each}
	</div>
	{#if stage}
		<div class="stage" role="tabpanel" aria-label={stage.label}>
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
	.pills {
		display: flex;
		flex-wrap: wrap;
		gap: 0.5rem;
	}
	button {
		border: 1px solid #8a9a83;
		border-radius: 999px;
		background: #fffdf7;
		color: #1f2a1d;
		padding: 0.3rem 0.9rem;
		font: inherit;
		cursor: pointer;
	}
	button.defended {
		border-color: #a3441f;
	}
	button.active {
		background: #2f5d2a;
		border-color: #2f5d2a;
		color: #fffdf7;
	}
	button:focus-visible {
		outline: 3px solid #c9822b;
		outline-offset: 2px;
	}
	.note {
		border-left: 4px solid #a3441f;
		background: #fbeee6;
		padding: 0.6rem 0.8rem;
		margin: 0.75rem 0 0;
		line-height: 1.5;
	}
	.description {
		line-height: 1.55;
		white-space: pre-line;
	}
	.source {
		color: #4a5547;
		font-size: 0.9rem;
	}
</style>
