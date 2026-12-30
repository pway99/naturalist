<script lang="ts">
	import type { InsectCardPhoto } from '#lib/api/index.ts';

	let { photos, total, name }: { photos: InsectCardPhoto[]; total: number; name: string } = $props();

	// View state only: which photo is large.
	let shown = $state(0);
	const photo = $derived(photos[shown] ?? photos[0]);

	const day = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });

	function caption(p: InsectCardPhoto): string {
		if (!p.yours) return `${name}, from the catalog`;
		return `Your photo, ${day.format(new Date(p.observedOn ?? p.added))}`;
	}
</script>

{#if photo}
	<div class="viewer">
		<figure>
			<img class="backdrop" src={`/photos/${photo.photo}/tile`} alt="" aria-hidden="true" />
			<img class="photo" src={`/photos/${photo.photo}`} alt={caption(photo)} />
			<span class="count">{shown + 1} of {photos.length}</span>
			<figcaption>
				{caption(photo)}
				{#if total > photos.length}
					<span class="more">· {photos.length} of {total} shown</span>
				{/if}
			</figcaption>
		</figure>
		{#if photos.length > 1}
			<div class="thumbs" role="group" aria-label="Photos">
				{#each photos as p, i (p.photo)}
					<button type="button" aria-pressed={i === shown} class={{ current: i === shown }} onclick={() => (shown = i)}>
						<img src={`/photos/${p.photo}/tile`} alt={`Show photo ${i + 1}`} />
					</button>
				{/each}
			</div>
		{/if}
	</div>
{:else}
	<p class="none">No photos yet.</p>
{/if}

<style>
	figure {
		position: relative;
		overflow: hidden;
		margin: 0;
		border-radius: 18px;
		background: var(--panel);
		aspect-ratio: 1;
	}
	.backdrop {
		position: absolute;
		inset: 0;
		width: 100%;
		height: 100%;
		object-fit: cover;
		filter: blur(24px) brightness(0.7);
		transform: scale(1.1);
	}
	.photo {
		position: relative;
		display: block;
		width: 100%;
		height: 100%;
		object-fit: contain;
	}
	.count {
		position: absolute;
		right: 0.75rem;
		top: 0.75rem;
		background: var(--amber);
		color: var(--ink);
		border-radius: 999px;
		padding: 0.1rem 0.7rem;
		font-size: 0.85rem;
		font-weight: 600;
	}
	figcaption {
		position: absolute;
		left: 0.75rem;
		bottom: 0.75rem;
		max-width: calc(100% - 1.5rem);
		box-sizing: border-box;
		background: var(--scrim);
		color: var(--card);
		border-radius: 14px;
		padding: 0.2rem 0.75rem;
		font-size: 0.875rem;
	}
	.thumbs {
		display: flex;
		gap: 0.5rem;
		margin-top: 0.5rem;
		/* room for the ring */
		padding: 0.25rem;
		overflow-x: auto;
	}
	.thumbs button {
		border: 2px solid transparent;
		border-radius: 12px;
		padding: 2px;
		background: none;
		cursor: pointer;
	}
	.thumbs button.current {
		border-color: var(--ink);
	}
	.thumbs img {
		display: block;
		width: 4rem;
		height: 4rem;
		object-fit: cover;
		border-radius: 8px;
	}
	.none {
		color: var(--ink-soft);
		font-style: italic;
	}
</style>
