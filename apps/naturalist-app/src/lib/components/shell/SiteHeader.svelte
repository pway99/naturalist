<script lang="ts">
	import { currentEntry, ENTRIES } from '#lib/nav.ts';
	import { SITE_NAME } from '#lib/site.ts';
	import { afterNavigate } from '$app/navigation';
	import { resolve } from '$app/paths';
	import ConsoleMark from './ConsoleMark.svelte';
	import LevelPicker from './LevelPicker.svelte';

	/** The page's path inside the app: `/`, `/insects/battus-philenor`. */
	let { path }: { path: string } = $props();

	// View state only: whether the phone's menu is open. Any navigation closes it, one to the same page too.
	let open = $state(false);
	afterNavigate(() => (open = false));
	const current = $derived(currentEntry(path));
	let button: HTMLButtonElement | undefined = $state();
	let header: HTMLElement | undefined = $state();

	// The open menu lies over the page: it closes when the visitor turns to the page, by keyboard or by a press.
	const outside = (target: EventTarget | null) => target instanceof Node && !header?.contains(target);
	function closeFrom(target: EventTarget | null) {
		if (outside(target)) open = false;
	}

	function closeOnEscape(event: KeyboardEvent) {
		if (event.key !== 'Escape' || !open) return;
		open = false;
		button?.focus();
	}
</script>

<svelte:window onkeydown={closeOnEscape} onpointerdown={(event) => closeFrom(event.target)} />

<header bind:this={header} onfocusout={(event) => closeFrom(event.relatedTarget)}>
	<div class="inside">
		<a class="name" href={resolve('/')}>
			<svg viewBox="0 0 32 32" aria-hidden="true">
				<circle cx="16" cy="16" r="16" />
				<path d="M16 11v12M16 15c-2-5-8-5-8-1s6 4 8 1c2-5 8-5 8-1s-6 4-8 1" />
			</svg>
			<span class="words">{SITE_NAME}</span>
		</a>
		<LevelPicker />
		<button
			bind:this={button}
			type="button"
			aria-expanded={open}
			aria-controls="site-menu"
			onclick={() => (open = !open)}
		>
			Menu
		</button>
		<nav id="site-menu" class={{ open }} aria-label="Main">
			<ul>
				{#each ENTRIES as entry (entry.label)}
					<li style:--dot={`var(${entry.dot})`}>
						{#if 'route' in entry}
							<a
								href={resolve(entry.route)}
								aria-current={entry === current ? 'page' : undefined}>{entry.label}</a
							>
						{:else}
							<!-- A console page, outside the client: a full page load. -->
							<a href={entry.console} rel="external">
								{entry.label}
								<ConsoleMark />
							</a>
						{/if}
					</li>
				{/each}
			</ul>
		</nav>
	</div>
</header>

<style>
	/* It stays in reach while the page scrolls; app.css holds its height for what scrolls under it. */
	header {
		position: sticky;
		z-index: 2;
		top: 0;
		background: var(--header);
		border-bottom: 1px solid var(--pill-bar);
	}
	.inside {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		justify-content: space-between;
		gap: 0.6rem 0.75rem;
		max-width: 80rem;
		margin: 0 auto;
		padding: 0.9rem 2rem 0.6rem;
	}
	.name {
		display: flex;
		align-items: center;
		/* the level and the menu button stand together at the right */
		margin-right: auto;
		gap: 0.6rem;
		color: var(--ink);
		font-family: var(--display-font);
		font-size: 1.5rem;
		font-style: italic;
		font-weight: 700;
		text-decoration: none;
	}
	.name svg {
		flex: none;
		width: 2rem;
		height: 2rem;
	}
	.name circle {
		fill: var(--ink);
	}
	.name path {
		fill: none;
		stroke: var(--amber);
		stroke-width: 1.75;
		stroke-linecap: round;
		stroke-linejoin: round;
	}
	button {
		display: none;
		min-height: 2.75rem;
		border: 1px solid var(--line);
		border-radius: 14px;
		background: var(--card);
		color: var(--ink);
		padding: 0.4rem 1rem;
		font: inherit;
		font-weight: 600;
		cursor: pointer;
	}
	nav {
		flex-basis: 100%;
		/* the first entry's words line up with the name */
		margin-left: -0.65rem;
	}
	ul {
		display: flex;
		flex-wrap: wrap;
		gap: 0.15rem;
		list-style: none;
		margin: 0;
		padding: 0;
	}
	nav a {
		display: flex;
		align-items: center;
		gap: 0.4rem;
		border-radius: 14px;
		color: var(--ink);
		padding: 0.35rem 0.65rem;
		font-size: 0.9rem;
		text-decoration: none;
	}
	nav a::before {
		content: '';
		width: 0.55rem;
		height: 0.55rem;
		border-radius: 50%;
		background: var(--dot);
	}
	nav a:hover {
		background: var(--pill-bar);
	}
	nav a[aria-current] {
		background: var(--card);
		font-weight: 600;
	}
	@media (max-width: 52rem) {
		.inside {
			padding: 0.6rem 1rem;
		}
		.name {
			font-size: 1.2rem;
		}
		button {
			display: block;
		}
		nav {
			display: none;
			margin-left: 0;
		}
		nav.open {
			/* it hangs from the bar, over the page: opening or closing it moves nothing under a finger */
			position: absolute;
			top: 100%;
			right: 0;
			left: 0;
			display: block;
			box-sizing: border-box;
			background: var(--header);
			border-bottom: 1px solid var(--pill-bar);
			padding: 0 1rem 0.6rem;
			/* a long menu scrolls by itself: the bar does not move */
			max-height: calc(100dvh - var(--bar-height));
			overflow-y: auto;
		}
		ul {
			flex-direction: column;
		}
		nav a {
			min-height: 2.75rem;
			box-sizing: border-box;
			font-size: 1.05rem;
		}
	}
	/* The mark, the level and the button fit one line of a phone: the name is read by a screen reader only. */
	@media (max-width: 40rem) {
		.words {
			position: absolute;
			width: 1px;
			height: 1px;
			overflow: hidden;
			clip-path: inset(50%);
			white-space: nowrap;
		}
	}
</style>
