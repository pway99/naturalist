<script lang="ts">
	import { DEPTHS, type Depth } from '#lib/depth.ts';

	let { depth = $bindable() }: { depth: Depth } = $props();
</script>

<div class="pills" role="radiogroup" aria-label="Reading depth">
	{#each DEPTHS as option (option.key)}
		<button
			type="button"
			role="radio"
			aria-checked={depth === option.key}
			class={{ active: depth === option.key }}
			onclick={() => (depth = option.key)}
		>
			<span class="label">{option.label}</span>
			<span class="ages">{option.ages}</span>
		</button>
	{/each}
</div>

<style>
	.pills {
		display: flex;
		flex-wrap: wrap;
		gap: 0.5rem;
	}
	button {
		display: flex;
		flex-direction: column;
		align-items: center;
		border: 1px solid #8a9a83;
		border-radius: 999px;
		background: #fffdf7;
		color: #1f2a1d;
		padding: 0.35rem 0.9rem;
		font: inherit;
		cursor: pointer;
	}
	button.active {
		background: #2f5d2a;
		border-color: #2f5d2a;
		color: #fffdf7;
	}
	.label {
		font-weight: 600;
	}
	.ages {
		font-size: 0.75rem;
	}
	button:focus-visible {
		outline: 3px solid #c9822b;
		outline-offset: 2px;
	}
</style>
