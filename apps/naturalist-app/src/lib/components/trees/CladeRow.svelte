<script lang="ts">
	import type { InsectCladeStep } from '#lib/api/index.ts';

	let { steps, gap, animated }: { steps: InsectCladeStep[]; gap: string | null; animated: boolean } = $props();
</script>

<ol class="row" aria-label="Field-guide clades">
	{#each steps as step, position (step.clade)}
		<li class={{ node: true, 'step-in': animated }} style:--i={position}>
			<span class={{ box: true, current: position === steps.length - 1 && !gap }}>
				{step.label}
				{#if step.betweenRungs}
					<span class="flag" title="Not in EOL's tree">ⓘ</span>
				{/if}
			</span>
			{#if step.narrower.length > 0}
				<details class="menu">
					<summary aria-label="Narrower clades of {step.label}">▾</summary>
					<ul>
						{#each step.narrower as child (child.clade ?? child.label)}
							<li>{child.label}</li>
						{/each}
					</ul>
				</details>
			{/if}
		</li>
	{/each}
	{#if gap}
		<li class={{ node: true, gap: true, 'step-in': animated }} style:--i={steps.length}>
			<span class="box" title="This lineage isn't placed in the tree of life yet: research it and help map it">
				{gap} — not yet placed
			</span>
		</li>
	{/if}
</ol>
