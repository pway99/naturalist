<script lang="ts">
	let { kind }: { kind: string | null | undefined } = $props();

	const DRAWINGS: Record<string, string> = {
		insect: 'M16 11v12M16 14l-6-3M16 17h-7M16 20l-6 3M16 14l6-3M16 17h7M16 20l6 3M16 11l-3-4M16 11l3-4',
		plant: 'M16 24V9M16 17c-4 0-6-2-6-6 4 0 6 2 6 6M16 21c4 0 6-2 6-6-4 0-6 2-6 6',
		compound: 'M16 8l7 4v8l-7 4-7-4v-8z',
		product: 'M13 8h6M14 8v4l-3 4v8h10v-8l-3-4V8M11 18h10',
		'garden-program': 'M16 8v9M12 17h8v3c0 3-2 4-4 5-2-1-4-2-4-5zM13 8h6'
	};
</script>

<!-- For the eye alone: the words beside it say the same. Its colour is the `kind-*` class's around it. -->
<svg viewBox="0 0 32 32" aria-hidden="true">
	<circle cx="16" cy="16" r="16" />
	<path d={DRAWINGS[kind ?? ''] ?? 'M16 10v12M10 16h12'} />
</svg>

<style>
	svg {
		display: block;
		flex: none;
		width: 2.25rem;
		height: 2.25rem;
	}
	circle {
		fill: var(--kind-colour);
	}
	path {
		fill: none;
		stroke: var(--card);
		stroke-width: 1.75;
		stroke-linecap: round;
		stroke-linejoin: round;
	}
</style>
