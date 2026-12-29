<script lang="ts">
	import type { Snippet } from 'svelte';
	import '@fontsource-variable/fraunces';
	import '@fontsource-variable/fraunces/wght-italic.css';
	import '@fontsource-variable/source-sans-3';
	import '@fontsource-variable/source-sans-3/wght-italic.css';
	import '#lib/app.css';
	import SiteHeader from '#lib/components/shell/SiteHeader.svelte';
	import { resolve } from '$app/paths';
	import { page } from '$app/state';

	let { children }: { children: Snippet } = $props();

	// The path inside the app: `resolve('/')` is its base with a slash.
	const path = $derived(page.url.pathname.slice(resolve('/').length - 1) || '/');
</script>

<a class="skip" href="#content">Skip to content</a>
<SiteHeader {path} />
<main id="content" tabindex="-1">
	{@render children()}
</main>

<style>
	.skip {
		position: absolute;
		z-index: 3;
		left: 1rem;
		top: -4rem;
		background: var(--card);
		padding: 0.6rem 1rem;
		border-radius: 0 0 10px 10px;
	}
	.skip:focus {
		top: 0;
	}
	main {
		padding: 1.5rem 2rem 3rem;
		max-width: 80rem;
		margin: 0 auto;
	}
	main:focus {
		outline: none;
	}
	@media (max-width: 52rem) {
		main {
			padding: 1.25rem 1rem 2.5rem;
		}
	}
</style>
