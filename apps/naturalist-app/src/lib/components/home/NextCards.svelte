<script lang="ts">
	import { resolve } from '$app/paths';
</script>

<!-- Each card wears the colours of the kind it leads to (app.css). The pictures are for the eye alone. -->
<section aria-labelledby="next-heading">
	<h2 id="next-heading">Where to next?</h2>
	<div class="cards">
		<a class="card kind-insect" href={resolve('/insects')}>
			<svg viewBox="0 0 32 32" aria-hidden="true">
				<circle cx="16" cy="16" r="16" />
				<path d="M16 11v12M16 14l-6-3M16 17h-7M16 20l-6 3M16 14l6-3M16 17h7M16 20l6 3M16 11l-3-4M16 11l3-4" />
			</svg>
			<h3>Meet the insect orders</h3>
			<p>The big families of six-legged animals in our catalogue.</p>
		</a>
		<!-- A console page, outside the client: a full page load. -->
		<a class="card kind-plant" href="/zones" rel="external">
			<svg viewBox="0 0 32 32" aria-hidden="true">
				<circle cx="16" cy="16" r="16" />
				<path d="M16 24V9M16 17c-4 0-6-2-6-6 4 0 6 2 6 6M16 21c4 0 6-2 6-6-4 0-6 2-6 6" />
			</svg>
			<h3>
				Explore a place <span class="out" aria-hidden="true">↗</span>
				<span class="hidden">(opens the console)</span>
			</h3>
			<p>See the places naturalists here are watching.</p>
		</a>
		<a
			class="card kind-compound"
			href={resolve(`/?focus=${encodeURIComponent('chemistry/aristolochic-acid-i')}`)}
			data-sveltekit-preload-data="false"
		>
			<svg viewBox="0 0 32 32" aria-hidden="true">
				<circle cx="16" cy="16" r="16" />
				<path d="M16 8l7 4v8l-7 4-7-4v-8z" />
			</svg>
			<h3>Meet the chemistry</h3>
			<p>Why does the vine taste so bad? Follow aristolochic acid from leaf to wing.</p>
		</a>
	</div>
</section>

<style>
	h2 {
		font-family: var(--display-font);
		font-style: italic;
		font-size: 1.6rem;
		margin: 0 0 0.75rem;
	}
	.cards {
		display: grid;
		grid-template-columns: repeat(3, minmax(0, 1fr));
		gap: 1rem;
	}
	.card {
		border-radius: 18px;
		background: var(--kind-soft);
		color: var(--ink);
		padding: 1.25rem;
		text-decoration: none;
	}
	.card:hover h3 {
		text-decoration: underline;
		text-underline-offset: 3px;
	}
	svg {
		display: block;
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
	h3 {
		font-family: var(--display-font);
		font-size: 1.2rem;
		margin: 0.75rem 0 0.25rem;
	}
	p {
		margin: 0;
		color: var(--ink-soft);
		line-height: 1.45;
	}
	.out {
		font-family: var(--text-font);
		font-size: 0.9rem;
		font-weight: 400;
		line-height: 1;
		color: var(--ink-soft);
	}
	.hidden {
		position: absolute;
		width: 1px;
		height: 1px;
		overflow: hidden;
		clip-path: inset(50%);
		white-space: nowrap;
	}
	@media (max-width: 40rem) {
		.cards {
			grid-template-columns: 1fr;
		}
	}
</style>
