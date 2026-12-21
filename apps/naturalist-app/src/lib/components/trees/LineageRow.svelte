<script lang="ts">
	import type { InsectTreeStep } from '#lib/api/index.ts';

	let { steps, animated }: { steps: InsectTreeStep[]; animated: boolean } = $props();

	// As the console folds it (CladeTrail): the first two and the last three stay, and the middle folds once at least
	// two steps would fold. Whether it is open is view state.
	const HEAD = 2;
	const TAIL = 3;
	const folded = $derived(steps.length - HEAD - TAIL >= 2 ? steps.length - HEAD - TAIL : 0);
	let open = $state(false);
	const shown = $derived(
		steps
			.map((step, i) => ({ step, i }))
			.filter(({ i }) => open || folded === 0 || i < HEAD || i >= HEAD + folded)
	);
</script>

<ol class="row" aria-label="Evolutionary lineage">
	{#each shown as { step, i }, position (i)}
		{#if folded > 0 && !open && i === HEAD + folded}
			<li class="fold">
				<button type="button" onclick={() => (open = true)} title="Show every branching point between them">
					› {folded} more
				</button>
			</li>
		{/if}
		<li class={{ node: true, 'step-in': animated }} style:--i={position}>
			{#if step.rank}
				<span class="rank">{step.rank}</span>
			{:else}
				<span
					class="rank unranked"
					title="An unranked clade: an evolutionary branch with no Linnaean rank of its own">clade</span
				>
			{/if}
			<span class={{ box: true, current: i === steps.length - 1 }}>{step.label}</span>
		</li>
	{/each}
	{#if folded > 0 && open}
		<li class="fold">
			<button type="button" onclick={() => (open = false)} title="Fold the middle of the lineage again">fewer</button>
		</li>
	{/if}
</ol>
