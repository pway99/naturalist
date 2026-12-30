<!-- What the web's colours mean. It sits on the dark panel with the web. -->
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
		gap: 0.4rem 1rem;
		list-style: none;
		margin: 0;
		padding: 0;
		font-size: 0.875rem;
		color: var(--panel-text);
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
		background: var(--kind-on-panel);
	}
	.swatch.unknown {
		background: transparent;
		box-sizing: border-box;
		border: 1.5px dashed var(--panel-soft);
	}
</style>
