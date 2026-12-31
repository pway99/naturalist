<script lang="ts">
	import ConsoleMark from '#lib/components/shell/ConsoleMark.svelte';
	import PageHeading from '#lib/components/shell/PageHeading.svelte';
	import { MORE } from '#lib/nav.ts';
	import { resolve } from '$app/paths';
</script>

<div class="more">
	<PageHeading title="More" />
	<ul>
		{#each MORE as entry (entry.label)}
			<li style:--dot={`var(${entry.dot})`}>
				<h2>
					{#if 'route' in entry}
						<a href={resolve(entry.route)}>{entry.label}</a>
					{:else}
						<!-- A console page, outside the client: a full page load. -->
						<a href={entry.console} rel="external">{entry.label} <ConsoleMark /></a>
					{/if}
				</h2>
				<p>{entry.line}</p>
			</li>
		{/each}
	</ul>
</div>

<style>
	.more {
		display: flex;
		flex-direction: column;
		gap: 1.5rem;
	}
	ul {
		display: grid;
		grid-template-columns: repeat(auto-fill, minmax(min(100%, 20rem), 1fr));
		gap: 1rem;
		list-style: none;
		margin: 0;
		padding: 0;
	}
	/* The link's own box covers the card, so the whole card is the target and the line is not part of its name. */
	li {
		position: relative;
		border: 1px solid var(--rule);
		border-radius: 18px;
		background: var(--card);
		padding: 1.25rem;
	}
	li:hover {
		border-color: var(--line);
	}
	li:has(a:focus-visible) {
		outline: 3px solid var(--focus);
		outline-offset: 2px;
	}
	h2 {
		font-family: var(--display-font);
		font-size: 1.3rem;
		line-height: 1.2;
		margin: 0;
	}
	a {
		color: var(--ink);
		text-decoration: none;
	}
	a:focus-visible {
		outline: none;
	}
	a::before {
		content: '';
		display: inline-block;
		width: 0.7rem;
		height: 0.7rem;
		margin-right: 0.5rem;
		border-radius: 50%;
		background: var(--dot);
	}
	a::after {
		content: '';
		position: absolute;
		inset: 0;
	}
	p {
		margin: 0.4rem 0 0;
		color: var(--ink-soft);
		line-height: 1.45;
	}
</style>
