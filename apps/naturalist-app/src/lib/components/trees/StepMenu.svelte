<script lang="ts">
	let { label, items }: { label: string; items: { key: string; label: string }[] } = $props();

	let menu: HTMLDetailsElement | undefined = $state();
	let summary: HTMLElement | undefined = $state();
	let list: HTMLElement | undefined = $state();

	function closeOnEscape(event: KeyboardEvent) {
		if (event.key !== 'Escape' || !menu?.open) return;
		menu.open = false;
		summary?.focus();
	}

	/** Moves an opened list left by as much as it would pass the screen's edge. */
	function keepOnScreen() {
		if (!list) return;
		list.style.translate = '';
		const over = list.getBoundingClientRect().right + 16 - document.documentElement.clientWidth;
		if (menu?.open && over > 0) list.style.translate = `${-over}px`;
	}
</script>

<svelte:window onkeydown={closeOnEscape} />

<!-- The ▾ beside a step of a tree row. They share a name, so one at a time is open. -->
<details class="menu" name="step-menu" bind:this={menu} ontoggle={keepOnScreen}>
	<summary bind:this={summary} aria-label={label}>▾</summary>
	<ul bind:this={list}>
		{#each items as item (item.key)}
			<li>{item.label}</li>
		{/each}
	</ul>
</details>

<style>
	.menu {
		position: relative;
	}
	summary {
		display: grid;
		place-items: center;
		min-width: 1.5rem;
		min-height: 1.5rem;
		border-radius: 8px;
		list-style: none;
		cursor: pointer;
		color: var(--amber);
	}
	summary:hover {
		background: var(--panel-raised);
	}
	summary::-webkit-details-marker {
		display: none;
	}
	ul {
		position: absolute;
		z-index: 2;
		top: 100%;
		left: 0;
		min-width: 12rem;
		box-sizing: border-box;
		margin: 0.35rem 0 0;
		padding: 0.5rem 0.75rem;
		list-style: none;
		background: var(--card);
		color: var(--ink);
		border-radius: 10px;
		box-shadow: 0 6px 18px var(--shadow);
	}
	li {
		padding: 0.15rem 0;
	}
</style>
