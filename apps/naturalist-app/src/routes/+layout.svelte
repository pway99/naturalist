<script lang="ts">
	import type { Snippet } from 'svelte';
	import '@fontsource-variable/fraunces';
	import '@fontsource-variable/source-sans-3';
	import '#lib/app.css';

	let { children }: { children: Snippet } = $props();
</script>

<header class="site-header">
	<span class="name">The amateur Naturalist</span>
	<a href="/" rel="external">Naturalist console</a>
</header>
<main>
	{@render children()}
</main>

<style>
	.site-header {
		display: flex;
		justify-content: space-between;
		align-items: baseline;
		padding: 1rem 2rem;
		border-bottom: 1px solid #d8d3c4;
	}
	.name {
		font-family: var(--display-font);
		font-size: 1.5rem;
		font-weight: 600;
	}
	main {
		padding: 1.5rem 2rem 3rem;
		max-width: 80rem;
		margin: 0 auto;
	}
</style>
