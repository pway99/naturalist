<script lang="ts">
	import { loadStructure } from '#lib/api/index.ts';
	import { createViewer, drawMolecule, type MoleculeViewer } from '#lib/molecule.ts';
	import { onDestroy } from 'svelte';

	let { url, label }: { url: string; label: string } = $props();

	let host: HTMLElement;
	let status: 'loading' | 'shown' | 'absent' = $state('loading');
	// One viewer for as long as the card shows compounds: a browser allows only a few WebGL viewers on a page.
	let viewer: MoleculeViewer | undefined;
	let making: Promise<MoleculeViewer> | undefined;
	let gone = false;

	$effect(() => {
		let current = true;
		status = 'loading';
		draw(url, () => current && !gone);
		return () => {
			current = false;
			viewer?.spin(false);
		};
	});

	async function draw(from: string, wanted: () => boolean) {
		const molfile = await loadStructure(from);
		if (!wanted()) return;
		if (molfile === null) {
			status = 'absent';
			return;
		}
		try {
			const ready = await (making ??= createViewer(host));
			viewer = ready;
			if (!wanted()) return;
			status = 'shown';
			drawMolecule(ready, molfile);
		} catch {
			// no WebGL, or the library did not load: the card reads without a model, and the next one tries again
			if (!viewer) making = undefined;
			if (wanted()) status = 'absent';
		}
	}

	onDestroy(() => {
		gone = true;
		viewer?.spin(false);
	});

	/** The model turns by itself until the reader takes hold of it. */
	function hold() {
		viewer?.spin(false);
	}

	/** The wheel scrolls the page past the card; 3Dmol would zoom with it. */
	function passWheel(event: Event) {
		event.stopPropagation();
	}
</script>

<figure class={{ absent: status === 'absent' }}>
	<div class="stage">
		<div
			class="model"
			role="img"
			aria-label={`3D model of ${label}`}
			bind:this={host}
			onpointerdowncapture={hold}
			ontouchstartcapture={hold}
			onwheelcapture={passWheel}
		></div>
		{#if status === 'loading'}
			<p class="loading">Loading the 3D model…</p>
		{/if}
	</div>
	<figcaption>Drag to turn it</figcaption>
</figure>

<style>
	figure {
		margin: 0.75rem 0 0;
	}
	/* kept in the page, not removed, so the next compound can draw in it */
	.absent {
		display: none;
	}
	.stage {
		position: relative;
		height: 16rem;
		overflow: hidden;
		background: var(--molecule);
		border: 1px solid var(--rule);
		border-radius: 8px;
	}
	.model {
		position: absolute;
		inset: 0;
	}
	.loading {
		position: absolute;
		inset: 0;
		display: grid;
		place-items: center;
		margin: 0;
		background: var(--molecule);
		color: var(--ink-soft);
	}
	figcaption {
		margin-top: 0.3rem;
		font-size: 0.85rem;
		color: var(--ink-soft);
	}
</style>
