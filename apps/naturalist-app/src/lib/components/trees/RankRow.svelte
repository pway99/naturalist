<script lang="ts">
	import type { InsectRankStep } from '#lib/api/index.ts';
	import { resolve } from '$app/paths';

	let {
		steps,
		linkCatalogue,
		animated
	}: { steps: InsectRankStep[]; linkCatalogue: boolean; animated: boolean } = $props();

	// The catalogue's own clade is the last ranked clade above its own ranks (Class Insecta): with linkCatalogue it
	// leads back to the catalogue's front page, the orders.
	const root = $derived(steps.findLastIndex((step) => step.clade !== null));
	const scientific = (rank: string) => rank === 'Genus' || rank === 'Species';
</script>

<ol class="row" aria-label="Linnaean ranks">
	{#each steps as step, position (position)}
		<li class={{ node: true, 'step-in': animated }} style:--i={position}>
			<span class="rank">{step.rank}</span>
			{#if linkCatalogue && position === root && position !== steps.length - 1}
				<a class="box" href={resolve('/insects')}>{step.label}</a>
			{:else}
				<span class={{ box: true, current: position === steps.length - 1 }}>
					{#if scientific(step.rank)}<i>{step.label}</i>{:else}{step.label}{/if}
				</span>
			{/if}
			{#if step.peers.length > 0}
				<details class="menu">
					<summary aria-label="Other {step.rank.toLowerCase()} catalogues">▾</summary>
					<ul>
						{#each step.peers as peer (peer.catalogue)}
							<li>{peer.label}</li>
						{/each}
					</ul>
				</details>
			{/if}
		</li>
	{/each}
</ol>
