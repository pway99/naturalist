<script lang="ts">
	import type { RelationshipView } from '#lib/api/index.ts';
	import { DEFAULT_DEPTH, type Depth } from '#lib/depth.ts';
	import PageHeading from '#lib/components/shell/PageHeading.svelte';
	import Panel from '#lib/components/shell/Panel.svelte';
	import DepthPills from './DepthPills.svelte';
	import Legend from './Legend.svelte';
	import LinkList from './LinkList.svelte';
	import NextCards from './NextCards.svelte';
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
	<div class="top">
		<PageHeading
			title="Follow the thread"
			lead="The caterpillar to the vine it eats, the vine to the chemistry it makes. Tap anything in the web to see how it's connected."
		/>
		<DepthPills bind:depth />
	</div>
	<div class="columns">
		<Panel label="Relationships">
			<div class="web-box">
				<RelationshipWeb {view} bind:selected />
				<div class="foot">
					<Legend {view} />
					<p>The same links are listed below.</p>
				</div>
			</div>
		</Panel>
		{#if node}
			<SideCard {view} {node} {depth} />
		{/if}
	</div>
	<NextCards />
	<LinkList {view} />
</div>

<style>
	.home {
		display: flex;
		flex-direction: column;
		gap: 1.5rem;
	}
	.top {
		display: flex;
		flex-wrap: wrap;
		justify-content: space-between;
		align-items: flex-end;
		gap: 1rem 2rem;
	}
	.columns {
		display: grid;
		grid-template-columns: minmax(0, 1fr);
		gap: 1rem;
	}
	/* The box takes the panel's height, and the legend stays at its foot; beside a long side card the
	   web keeps its place and stays in view while the card is read. */
	.web-box {
		display: flex;
		flex-direction: column;
		justify-content: space-between;
		gap: 0.75rem;
		height: 100%;
	}
	.web-box > :global(.web) {
		position: sticky;
		top: 1rem;
	}
	.foot {
		display: flex;
		flex-wrap: wrap;
		justify-content: space-between;
		gap: 0.4rem 1.5rem;
	}
	.foot p {
		margin: 0;
		font-size: 0.875rem;
		color: var(--panel-soft);
	}
	@media (min-width: 64rem) {
		.columns {
			grid-template-columns: minmax(0, 5fr) minmax(16rem, 2fr);
		}
	}
</style>
