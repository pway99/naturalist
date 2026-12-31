<script lang="ts">
	import ConsoleMark from '#lib/components/shell/ConsoleMark.svelte';

	/** Where a sighting of the entry is recorded; null for what cannot be seen as an organism. The server says which. */
	let { sightingUrl }: { sightingUrl: string | null } = $props();
</script>

{#if sightingUrl}
	<section aria-labelledby="seen-heading">
		<h2 id="seen-heading">Have you seen one?</h2>
		<!-- Console pages, outside the client: full page loads, which ask for a sign-in. -->
		<p>
			<a class="primary" href={sightingUrl} rel="external">Record a sighting <ConsoleMark /></a>
			<a href="/journal/stakeouts/zone/new" rel="external">Watch a place <ConsoleMark /></a>
		</p>
	</section>
{/if}

<style>
	section {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 0.75rem 1.5rem;
		border: 1px solid var(--rule);
		border-radius: 18px;
		background: var(--card);
		padding: 1.1rem 1.25rem;
	}
	h2 {
		font-family: var(--display-font);
		font-size: 1.3rem;
		line-height: 1.2;
		margin: 0;
	}
	p {
		display: flex;
		flex-wrap: wrap;
		gap: 0.6rem;
		margin: 0;
	}
	a {
		display: inline-flex;
		align-items: center;
		gap: 0.35rem;
		min-height: 2.75rem;
		box-sizing: border-box;
		border: 1px solid var(--ink);
		border-radius: 999px;
		color: var(--ink);
		padding: 0.4rem 1.1rem;
		font-weight: 600;
		text-decoration: none;
	}
	a.primary {
		background: var(--ink);
		color: var(--card);
	}
</style>
