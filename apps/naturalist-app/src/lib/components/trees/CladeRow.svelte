<script lang="ts">
	import type { InsectCladeStep } from '#lib/api/index.ts';
	import StepMenu from './StepMenu.svelte';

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
				<StepMenu
					label="Narrower clades of {step.label}"
					items={step.narrower.map((child) => ({ key: child.clade ?? child.label, label: child.label }))}
				/>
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
