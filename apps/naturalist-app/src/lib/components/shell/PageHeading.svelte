<script lang="ts">
	let { eyebrow, title, lead }: { eyebrow?: string; title: string; lead?: string } = $props();
</script>

<header>
	{#if eyebrow}<span class="eyebrow">{eyebrow}</span>{/if}
	<h1>{title}</h1>
	{#if lead}<p>{lead}</p>{/if}
</header>

<style>
	.eyebrow {
		font-size: 0.8rem;
		font-weight: 600;
		letter-spacing: 0.12em;
		text-transform: uppercase;
		color: var(--accent-text);
	}
	h1 {
		font-family: var(--display-font);
		font-style: italic;
		font-weight: 700;
		font-size: clamp(2rem, 7vw, 2.75rem);
		line-height: 1.15;
		margin: 0.25rem 0;
	}
	p {
		max-width: 36rem;
		margin: 0;
		line-height: 1.5;
	}
</style>
