<script lang="ts">
	import type { RelationshipView } from '#lib/api/index.ts';
	import { kindsIn } from '#lib/web.ts';
	import { kindClass } from './kinds';

	let { view }: { view: RelationshipView } = $props();
	const kinds = $derived(kindsIn(view));
</script>

<ul class="legend" aria-label="Legend">
	{#each kinds as entry (entry.kindLabel)}
		<li><span class="swatch {kindClass(entry.kind)}" aria-hidden="true"></span>{entry.kindLabel}</li>
	{/each}
	<li><span class="swatch unknown" aria-hidden="true"></span>Not catalogued yet</li>
</ul>

<style>
	.legend {
		display: flex;
		flex-wrap: wrap;
		gap: 1rem;
		list-style: none;
		margin: 0;
		padding: 0;
		font-size: 0.875rem;
	}
	li {
		display: flex;
		align-items: center;
		gap: 0.4rem;
	}
	.swatch {
		width: 0.9rem;
		height: 0.9rem;
		border-radius: 50%;
		background: var(--kind-colour);
	}
	.swatch.unknown {
		background: transparent;
		border: 2px dashed var(--line);
	}
</style>
