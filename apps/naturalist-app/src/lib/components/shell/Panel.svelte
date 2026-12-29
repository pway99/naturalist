<script lang="ts">
	import type { Snippet } from 'svelte';

	let { label, children }: { label: string; children: Snippet } = $props();
</script>

<!-- The dark panel: light text, and amber for what is chosen or focused. -->
<section class="panel" aria-label={label}>
	{@render children()}
</section>

<style>
	.panel {
		--focus: var(--amber);
		background: var(--panel);
		color: var(--panel-text);
		border-radius: 18px;
		padding: 1.25rem 1.5rem;
	}
	@media (max-width: 40rem) {
		.panel {
			padding: 1rem;
		}
	}
</style>
