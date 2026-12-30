<script lang="ts">
	import type { InsectRankStep } from '#lib/api/index.ts';
	import { resolve } from '$app/paths';
	import StepMenu from './StepMenu.svelte';

	let {
		steps,
		linkCatalogue,
		animated
	}: {
		steps: InsectRankStep[];
		/** Whether the clade the catalogue sits under (Class Insecta) leads back to its front page, the orders. */
		linkCatalogue: boolean;
		animated: boolean;
	} = $props();
</script>

<ol class="row" aria-label="Linnaean ranks">
	{#each steps as step, position (position)}
		<li class={{ node: true, 'step-in': animated }} style:--i={position}>
			<span class="rank">{step.rank}</span>
			{#if linkCatalogue && step.catalogueRoot && position !== steps.length - 1}
				<a class="box" href={resolve('/insects')}>{step.label}</a>
			{:else}
				<span class={{ box: true, current: position === steps.length - 1 }}>
					{#if step.genusOrBelow}<i>{step.label}</i>{:else}{step.label}{/if}
				</span>
			{/if}
			{#if step.peers.length > 0}
				<StepMenu
					label="Other {step.rank.toLowerCase()} catalogues"
					items={step.peers.map((peer) => ({ key: peer.catalogue, label: peer.label }))}
				/>
			{/if}
		</li>
	{/each}
</ol>
