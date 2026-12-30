<script lang="ts" module>
	interface Drawing {
		/** The wings, closed shapes in the order's own form. */
		wings: string;
		/** The body, from below the head down. */
		body: string;
		/** Lines: legs, feelers, a seam. */
		lines?: string;
	}

	// 48 × 48, the head at 24, 11. A look, not a key: enough of each order's shape to tell the cards apart.
	const DRAWINGS = {
		blattodea: {
			wings: 'M24 14C34 14 35 24 33 32C31 39 27 43 24 44C21 43 17 39 15 32C13 24 14 14 24 14Z',
			body: 'M24 13C27 13 28 20 28 26C28 33 26 38 24 38C22 38 20 33 20 26C20 20 21 13 24 13Z',
			lines: 'M22 8C19 4 16 3 12 3M26 8C29 4 32 3 36 3'
		},
		coleoptera: {
			wings: 'M23 16C13 15 11 25 12 32C13 39 18 43 23 43ZM25 16C35 15 37 25 36 32C35 39 30 43 25 43Z',
			body: 'M24 13C27 13 28 17 27 21C27 30 26 38 24 40C22 38 21 30 21 21C20 17 21 13 24 13Z',
			lines: 'M22 8L18 4M26 8L30 4'
		},
		diptera: {
			wings: 'M22 19C14 13 5 14 4 18C4 22 14 25 22 23ZM26 19C34 13 43 14 44 18C44 22 34 25 26 23Z',
			body: 'M24 14C28 14 29 19 28 23C29 30 27 36 24 37C21 36 19 30 20 23C19 19 20 14 24 14Z'
		},
		hemiptera: {
			wings: 'M24 14L37 20L34 41L24 44L14 41L11 20Z',
			body: 'M24 13C27 13 28 19 28 25C28 31 26 36 24 37C22 36 20 31 20 25C20 19 21 13 24 13Z',
			lines: 'M22 8L18 4M26 8L30 4'
		},
		hymenoptera: {
			wings:
				'M22 18C15 10 6 11 5 15C5 20 14 23 22 21ZM26 18C33 10 42 11 43 15C43 20 34 23 26 21ZM22 22C15 21 9 24 10 28C12 31 19 28 22 25ZM26 22C33 21 39 24 38 28C36 31 29 28 26 25Z',
			body: 'M24 14C27 14 28 18 27 21L25 25C29 27 29 36 24 42C19 36 19 27 23 25L21 21C20 18 21 14 24 14Z',
			lines: 'M22 8L18 4M26 8L30 4'
		},
		lepidoptera: {
			wings:
				'M22 20C18 9 5 8 4 15C3 23 11 27 22 25ZM26 20C30 9 43 8 44 15C45 23 37 27 26 25ZM22 25C12 26 8 32 11 37C15 42 21 36 23 29ZM26 25C36 26 40 32 37 37C33 42 27 36 25 29Z',
			body: 'M24 14C27 14 27 20 27 25C27 31 26 37 24 38C22 37 21 31 21 25C21 20 21 14 24 14Z',
			lines: 'M23 8C22 5 20 3 17 2M25 8C26 5 28 3 31 2'
		},
		mantodea: {
			wings: 'M22 19L11 7L9 13L20 25ZM26 19L37 7L39 13L28 25ZM23 25L15 43L23 44ZM25 25L33 43L25 44Z',
			body: 'M24 13C26 13 26 20 26 26C26 34 26 40 24 43C22 40 22 34 22 26C22 20 22 13 24 13Z'
		},
		neuroptera: {
			wings: 'M22 17C10 14 5 24 7 33C9 40 17 41 22 29ZM26 17C38 14 43 24 41 33C39 40 31 41 26 29Z',
			body: 'M24 14C26 14 27 19 27 24C27 31 26 37 24 39C22 37 21 31 21 24C21 19 22 14 24 14Z',
			lines: 'M23 8L19 3M25 8L29 3'
		},
		odonata: {
			wings:
				'M22 16L4 14C1 15 1 19 4 20L22 20ZM26 16L44 14C47 15 47 19 44 20L26 20ZM22 22L5 23C2 24 2 28 5 29L22 26ZM26 22L43 23C46 24 46 28 43 29L26 26Z',
			body: 'M24 13C27 13 28 18 27 23C26 26 26 38 25 45H23C22 38 22 26 21 23C20 18 21 13 24 13Z'
		},
		orthoptera: {
			wings: 'M22 19L6 27L9 41L22 32ZM26 19L42 27L39 41L26 32Z',
			body: 'M24 13C27 13 28 19 28 25C28 33 26 41 24 43C22 41 20 33 20 25C20 19 21 13 24 13Z',
			lines: 'M23 8C21 4 17 3 13 4M25 8C27 4 31 3 35 4'
		},
		insect: {
			wings: 'M22 18C15 14 8 17 8 23C9 30 17 31 22 26ZM26 18C33 14 40 17 40 23C39 30 31 31 26 26Z',
			body: 'M24 14C27 14 28 19 28 24C28 31 26 37 24 39C22 37 20 31 20 24C20 19 21 14 24 14Z',
			lines: 'M22 8L18 4M26 8L30 4M21 30L14 36M27 30L34 36'
		}
	} satisfies Record<string, Drawing>;
	type DrawnOrder = keyof typeof DRAWINGS;

	const isDrawn = (slug: string): slug is DrawnOrder => Object.hasOwn(DRAWINGS, slug);
</script>

<script lang="ts">
	let { slug }: { slug: string } = $props();

	/** An order the catalogue gains later has no drawing of its own: it gets the general insect. */
	const drawn: DrawnOrder = $derived(isDrawn(slug) ? slug : 'insect');
	const drawing: Drawing = $derived(DRAWINGS[drawn]);
</script>

<!-- The wings take the colour of the card they are on, --colour. -->
<svg viewBox="0 0 48 48" width="48" height="48" data-order={drawn} aria-hidden="true">
	{#if drawing.lines}<path class="lines" d={drawing.lines} />{/if}
	<path class="wings" d={drawing.wings} />
	<path class="body" d={drawing.body} />
	<circle class="body" cx="24" cy="11" r="4" />
</svg>

<style>
	svg {
		--wing: color-mix(in srgb, var(--accent-text) 45%, var(--colour, var(--card)));
		display: block;
	}
	.wings {
		fill: var(--wing);
		stroke: var(--ink-soft);
		stroke-width: 1.25;
		stroke-linejoin: round;
	}
	.body {
		fill: var(--ink);
	}
	.lines {
		fill: none;
		stroke: var(--ink);
		stroke-width: 1.5;
		stroke-linecap: round;
	}
</style>
