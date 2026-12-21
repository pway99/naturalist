<script lang="ts">
	import type { RelationshipView } from '#lib/api/index.ts';
	import { DEFAULT_DEPTH, type Depth } from '#lib/depth.ts';
	import DepthPills from './DepthPills.svelte';
	import Legend from './Legend.svelte';
	import LinkList from './LinkList.svelte';
	import RelationshipWeb from './RelationshipWeb.svelte';
	import SideCard from './SideCard.svelte';

	let { view }: { view: RelationshipView } = $props();

	// View state only (ADR-030 D3): which node is selected, and how deep to read.
	// svelte-ignore state_referenced_locally
	let selected = $state(view.focus);
	let depth: Depth = $state(DEFAULT_DEPTH);
	const node = $derived(view.nodes.find((n) => n.id === selected) ?? view.nodes[0]);
</script>

<div class="home">
	<section class="web-column" aria-label="Relationships">
		<RelationshipWeb {view} bind:selected />
		<Legend {view} />
		<LinkList {view} />
	</section>
	<aside class="card-column">
		<DepthPills bind:depth />
		{#if node}
			<SideCard {view} {node} {depth} />
		{/if}
	</aside>
</div>

<style>
	.home {
		display: grid;
		grid-template-columns: minmax(0, 3fr) minmax(18rem, 2fr);
		gap: 2rem;
		align-items: start;
	}
	.card-column {
		display: flex;
		flex-direction: column;
		gap: 1rem;
	}
	@media (max-width: 52rem) {
		.home {
			grid-template-columns: 1fr;
		}
	}
</style>
