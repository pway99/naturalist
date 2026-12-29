<script lang="ts">
	import { currentEntry, ENTRIES } from '#lib/nav.ts';
	import { SITE_NAME } from '#lib/site.ts';
	import { resolve } from '$app/paths';

	/** The page's path inside the app: `/`, `/insects/battus-philenor`. */
	let { path }: { path: string } = $props();

	// View state only: whether the phone's menu is open. It belongs to one page, so a change of page closes it.
	let openedAt: string | null = $state(null);
	const open = $derived(openedAt === path);
	const current = $derived(currentEntry(path));
	let button: HTMLButtonElement | undefined = $state();

	function closeOnEscape(event: KeyboardEvent) {
		if (event.key !== 'Escape' || !open) return;
		openedAt = null;
		button?.focus();
	}
</script>

<svelte:window onkeydown={closeOnEscape} />

<header>
	<div class="inside">
		<a class="name" href={resolve('/')}>{SITE_NAME}</a>
		<button
			bind:this={button}
			type="button"
			aria-expanded={open}
			aria-controls="site-menu"
			onclick={() => (openedAt = open ? null : path)}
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
								aria-current={entry === current ? 'page' : undefined}
								onclick={() => (openedAt = null)}>{entry.label}</a
							>
						{:else}
							<!-- A console page, outside the client: a full page load. -->
							<a href={entry.console} rel="external">
								{entry.label}
								<span class="out" aria-hidden="true">↗</span>
								<span class="hidden">(opens the console)</span>
							</a>
						{/if}
					</li>
				{/each}
			</ul>
		</nav>
	</div>
</header>

<style>
	header {
		background: var(--header);
		border-bottom: 1px solid var(--pill-bar);
	}
	.inside {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		justify-content: space-between;
		gap: 0.6rem 1.5rem;
		max-width: 80rem;
		margin: 0 auto;
		padding: 0.9rem 2rem 0.6rem;
	}
	.name {
		color: var(--ink);
		font-family: var(--display-font);
		font-size: 1.5rem;
		font-style: italic;
		font-weight: 700;
		text-decoration: none;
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
		font-size: 0.95rem;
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
	.out {
		font-size: 0.75rem;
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
			display: block;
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
</style>
