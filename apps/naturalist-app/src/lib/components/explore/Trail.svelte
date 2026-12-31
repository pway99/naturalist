<script lang="ts">
	import { plainClick } from '#lib/clicks.ts';
	import type { Stop } from '#lib/trail.ts';
	import { resolve } from '$app/paths';

	interface Props {
		/** The stops before this one, oldest first. */
		trail: Stop[];
		/** The name of the entry in the centre. */
		current: string;
		/** Goes back to the stop at this place in the trail. */
		onback: (index: number) => void;
		/** What to say when the stop chosen last could not be had. */
		refused?: string | undefined;
	}

	let { trail, current, onback, refused }: Props = $props();
</script>

{#if trail.length > 0}
	<nav aria-labelledby="trail-heading">
		<h2 id="trail-heading">Your trail</h2>
		<ol>
			<!-- A stop may come twice, so its place is its key. -->
			{#each trail as stop, index (index)}
				<li>
					<a
						href={resolve(`/?focus=${encodeURIComponent(stop.id)}`)}
						data-sveltekit-preload-data="false"
						onclick={plainClick(() => onback(index))}>{stop.label}</a
					>
				</li>
			{/each}
			<li><span aria-current="page">{current}</span></li>
		</ol>
		{#if refused}<p>{refused}</p>{/if}
	</nav>
{/if}

<style>
	nav {
		display: flex;
		flex-wrap: wrap;
		align-items: baseline;
		gap: 0.25rem 1rem;
	}
	h2 {
		font-family: var(--display-font);
		font-size: 1.1rem;
		margin: 0;
	}
	ol {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		list-style: none;
		margin: 0;
		padding: 0;
	}
	li {
		display: flex;
		align-items: center;
	}
	li + li::before {
		content: '›';
		content: '›' / '';
		padding: 0 0.6rem;
		color: var(--ink-soft);
	}
	a,
	span {
		padding: 0.45rem 0;
	}
	span {
		font-weight: 600;
	}
	p {
		flex-basis: 100%;
		margin: 0;
		font-weight: 600;
		line-height: 1.5;
	}
</style>
