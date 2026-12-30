<script lang="ts">
	import type { InsectCardStage, InsectSpeciesView } from '#lib/api/index.ts';
	import Panel from '#lib/components/shell/Panel.svelte';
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
	const title = $derived(defence ? 'Armour at every stage' : 'Life stages');
	// An edge tells the defended stages from the rest; when every stage is defended there is nothing to tell apart.
	const mixed = $derived(stages.some((s) => !s.defence));
	const stage = $derived(stages.find((s) => s.kind === open));
</script>

<Panel label={title}>
	<h2>{title}</h2>
	<PillSwitch
		legend="Life stage"
		options={stages.map((s) => ({ value: s.kind, label: s.label, marked: mixed && !!s.defence }))}
		value={open}
		onpick={(kind) => (open = kind)}
		onPanel
	/>
	{#if stage}
		<div role="group" aria-label={stage.label}>
			{#if stage.defence}
				<div class="note">
					<p class="role">{stage.defence.role}</p>
					<p>{stage.defence.note}</p>
					{#if stage.defence.compounds.length > 0}
						<p class="compounds">
							Carries
							{#each stage.defence.compounds as c, i (c.id)}
								<a href={resolve(`/?focus=${encodeURIComponent(c.id)}`)}>{c.label}</a>{i < stage.defence.compounds.length - 1 ? ', ' : '.'}
							{/each}
						</p>
					{/if}
				</div>
			{/if}
			<p class="description">{stage.description[depth]}</p>
		</div>
	{/if}
	{#if defence?.sourceCompounds}
		<p class="source">Source compounds: {defence.sourceCompounds}</p>
	{/if}
</Panel>

<style>
	h2 {
		font-family: var(--display-font);
		font-style: italic;
		font-size: 1.6rem;
		margin: 0 0 0.75rem;
	}
	.note {
		background: var(--panel-raised);
		border-radius: 12px;
		padding: 0.8rem 1rem;
		margin-top: 1rem;
		line-height: 1.5;
	}
	.note p {
		margin: 0;
	}
	.note .role {
		color: var(--amber);
		font-size: 0.75rem;
		font-weight: 600;
		letter-spacing: 0.1em;
		text-transform: uppercase;
		margin-bottom: 0.2rem;
	}
	.note .compounds {
		margin-top: 0.5rem;
	}
	.note a {
		color: var(--amber);
	}
	.description {
		line-height: 1.55;
		white-space: pre-line;
	}
	.source {
		margin-bottom: 0;
		color: var(--panel-soft);
		font-size: 0.9rem;
	}
</style>
