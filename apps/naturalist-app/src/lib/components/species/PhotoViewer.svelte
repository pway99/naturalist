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
		<div class="stage">
			<img class="backdrop" src={`/photos/${photo.photo}/tile`} alt="" aria-hidden="true" />
			<img class="photo" src={`/photos/${photo.photo}`} alt={caption(photo)} />
			<span class="count">{shown + 1} of {photos.length}</span>
		</div>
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
		margin: 0;
	}
	.stage {
		position: relative;
		overflow: hidden;
		border-radius: 12px;
		background: #1f2a1d;
		aspect-ratio: 4 / 3;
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
		bottom: 0.75rem;
		background: rgb(31 42 29 / 80%);
		color: #fffdf7;
		border-radius: 999px;
		padding: 0.1rem 0.6rem;
		font-size: 0.85rem;
	}
	figcaption {
		margin-top: 0.4rem;
		color: #4a5547;
		font-size: 0.9rem;
	}
	.thumbs {
		display: flex;
		gap: 0.5rem;
		margin-top: 0.5rem;
		overflow-x: auto;
	}
	.thumbs button {
		border: 2px solid transparent;
		border-radius: 8px;
		padding: 0;
		background: none;
		cursor: pointer;
	}
	.thumbs button.current {
		border-color: #2f5d2a;
	}
	.thumbs img {
		display: block;
		width: 4rem;
		height: 4rem;
		object-fit: cover;
		border-radius: 6px;
	}
	button:focus-visible {
		outline: 3px solid #c9822b;
		outline-offset: 2px;
	}
	.none {
		color: #4a5547;
		font-style: italic;
	}
</style>
