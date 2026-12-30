<script lang="ts">
	import type { RelationshipView } from '#lib/api/index.ts';
	import { labelOf, listed } from '#lib/web.ts';

	let { view }: { view: RelationshipView } = $props();
	const links = $derived(listed(view));
</script>

<details class="link-list" id="link-list">
	<summary>The same links, as a list</summary>
	<ul>
		{#each links as link (`${link.from} ${link.label} ${link.to}`)}
			<li>
				{labelOf(view, link.from)} <em>{link.label}</em>
				{labelOf(view, link.to)}{link.inherited ? ` (inherited from ${link.inherited})` : ''}
			</li>
		{/each}
	</ul>
</details>

<style>
	.link-list {
		background: var(--card);
		border: 1px solid var(--rule);
		border-radius: 18px;
		padding: 0.9rem 1.25rem;
	}
	summary {
		cursor: pointer;
		font-weight: 600;
	}
	ul {
		margin: 0.5rem 0 0;
		padding-left: 1.25rem;
	}
</style>
