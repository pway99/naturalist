<script lang="ts">
	import { webs, type RelationshipView } from '#lib/api/index.ts';
	import { DEFAULT_DEPTH, type Depth } from '#lib/depth.ts';
	import PageHeading from '#lib/components/shell/PageHeading.svelte';
	import Panel from '#lib/components/shell/Panel.svelte';
	import { labelOf } from '#lib/web.ts';
	import { beforeNavigate, goto } from '$app/navigation';
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import DepthPills from './DepthPills.svelte';
	import Legend from './Legend.svelte';
	import LinkList from './LinkList.svelte';
	import NextCards from './NextCards.svelte';
	import RelationshipWeb from './RelationshipWeb.svelte';
	import SideCard from './SideCard.svelte';

	interface Props {
		view: RelationshipView;
		/** The focus the address asks for and the page could not get, '' when it names none. */
		missed?: string | undefined;
	}

	let { view, missed }: Props = $props();

	const holds = (id: string) => view.nodes.some((n) => n.id === id);

	// View state only (ADR-030 D3): which node's card is shown, which web could not be had, which one is being fetched,
	// and how deep to read. A choice assigns the first two; the next web sets them anew.
	let selected = $derived(missed !== undefined && holds(missed) ? missed : view.focus);
	let failed = $derived.by(() => {
		// read so that each web handed over clears a failure even when the address never missed one
		void view;
		return missed;
	});
	// An object for each choice, so that a circle chosen, left and chosen again counts once.
	let pending: { id: string } | undefined = $state.raw();
	let depth: Depth = $state(DEFAULT_DEPTH);

	const node = $derived(view.nodes.find((n) => n.id === selected) ?? view.nodes[0]);
	const status = $derived.by(() => {
		const centre = labelOf(view, view.focus);
		if (failed !== undefined) {
			const web = holds(failed) ? `The web around ${labelOf(view, failed)}` : 'That web';
			return `${web} could not be drawn just now. You are still at ${centre}.`;
		}
		return selected === view.focus ? `${centre} is now in the centre.` : `Showing ${labelOf(view, selected)}.`;
	});

	/** Moves to the web around a circle once it is here; one with no web of its own only shows its card. */
	async function choose(id: string) {
		if (id === pending?.id) return;
		const focusable = view.nodes.find((n) => n.id === id)?.focusable;
		if (id === view.focus || !focusable) {
			pending = undefined;
			selected = id;
			failed = undefined;
			return;
		}
		const choice = { id };
		pending = choice;
		const answer = await webs.around(id);
		// another circle was chosen meanwhile, or the visitor left
		if (pending !== choice) return;
		if (answer.kind === 'view') {
			// The address may already ask for this web, when the page could not get it: a second stop there would make
			// Back seem stuck, so that stop is loaded again instead.
			const here = page.url.searchParams.get('focus') === id;
			await goto(resolve(`/?focus=${encodeURIComponent(id)}`), { reset: false, replace: here, refreshAll: here });
		} else {
			pending = undefined;
			selected = id;
			failed = id;
		}
	}

	beforeNavigate(() => {
		pending = undefined;
	});
</script>

<div class="home">
	<PageHeading
		title="Follow the thread"
		lead="The caterpillar to the vine it eats, the vine to the chemistry it makes. Tap anything in the web to see how it's connected."
	/>
	<div class="columns">
		<Panel label="Relationships">
			<div class="web-box">
				<div class="stage">
					<RelationshipWeb {view} selected={pending?.id ?? selected} onchoose={choose} />
				</div>
				<div class="foot">
					<Legend {view} />
					<p>The same links are listed below.</p>
					<p class={['said', { hidden: failed === undefined }]} role="status">{status}</p>
				</div>
			</div>
		</Panel>
		<div class="reading">
			<DepthPills bind:depth />
			{#if node}
				<SideCard {view} {node} {depth} />
			{/if}
		</div>
	</div>
	<NextCards />
	<LinkList {view} />
</div>

<style>
	.home {
		display: flex;
		flex-direction: column;
		gap: 1.5rem;
	}
	.columns {
		display: grid;
		grid-template-columns: minmax(0, 1fr);
		gap: 1rem;
	}
	/* The switch sits on the card whose words it changes: beside the web, or below it on a narrow screen. */
	.reading {
		container-type: inline-size;
		display: flex;
		flex-direction: column;
		gap: 0.75rem;
		min-width: 0;
	}
	.reading > :global(.card) {
		flex: 1;
	}
	/* Where the four levels do not fit in one row they stand two by two, none left on a line of its own. */
	@container (max-width: 25rem) {
		.reading > :global(fieldset) {
			display: grid;
			grid-template-columns: 1fr 1fr;
			width: auto;
		}
	}
	/* The box takes the panel's height, and the legend stays at its foot; beside a long side card the
	   web keeps its place and stays in view while the card is read. The stage ends above the legend, so the web never
	   slides over it. */
	.web-box {
		display: flex;
		flex-direction: column;
		gap: 0.75rem;
		height: 100%;
	}
	.stage {
		flex: 1;
	}
	.stage > :global(.web) {
		position: sticky;
		top: 1rem;
	}
	.foot {
		position: relative;
		display: flex;
		flex-wrap: wrap;
		justify-content: space-between;
		gap: 0.4rem 1.5rem;
	}
	.foot p {
		margin: 0;
		font-size: 0.875rem;
		color: var(--panel-soft);
	}
	.foot .said {
		flex-basis: 100%;
		font-size: 1rem;
		color: var(--panel-text);
	}
	/* read by a screen reader only */
	.foot .hidden {
		position: absolute;
		width: 1px;
		height: 1px;
		overflow: hidden;
		clip-path: inset(50%);
		white-space: nowrap;
	}
	@media (min-width: 64rem) {
		.columns {
			grid-template-columns: minmax(0, 5fr) minmax(16rem, 2fr);
		}
	}
</style>
