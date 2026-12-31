<script lang="ts">
	import { DEPTHS } from '#lib/depth.ts';
	import { reading } from '#lib/reading.svelte.ts';
</script>

<!-- The browser's own drop-down: a phone opens its familiar picker, and the keyboard works by itself. -->
<span class="level">
	<select aria-label="Reading level" bind:value={reading.depth}>
		{#each DEPTHS as { key, label } (key)}
			<option value={key}>{label}</option>
		{/each}
	</select>
	<svg viewBox="0 0 12 8" aria-hidden="true"><path d="M1 1.5l5 5 5-5" /></svg>
</span>

<style>
	.level {
		position: relative;
		display: inline-flex;
		align-items: center;
	}
	select {
		appearance: none;
		min-height: 2.75rem;
		border: 1px solid var(--line);
		border-radius: 14px;
		background: var(--card);
		color: var(--ink);
		padding: 0.4rem 2rem 0.4rem 0.9rem;
		font: inherit;
		font-weight: 600;
		cursor: pointer;
	}
	svg {
		position: absolute;
		right: 0.8rem;
		width: 0.7rem;
		pointer-events: none;
	}
	path {
		fill: none;
		stroke: var(--ink);
		stroke-width: 2;
		stroke-linecap: round;
		stroke-linejoin: round;
	}
</style>
