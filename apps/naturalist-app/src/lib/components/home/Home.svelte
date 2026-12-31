<script lang="ts">
	import { webs, type RelationshipView } from '#lib/api/index.ts';
	import { takeArrival } from '#lib/arrival.ts';
	import { reading } from '#lib/reading.svelte.ts';
	import Questions from '#lib/components/explore/Questions.svelte';
	import SeenOne from '#lib/components/explore/SeenOne.svelte';
	import Trail from '#lib/components/explore/Trail.svelte';
	import PageHeading from '#lib/components/shell/PageHeading.svelte';
	import Panel from '#lib/components/shell/Panel.svelte';
	import { backTo, onward, type Stop } from '#lib/trail.ts';
	import { labelOf, notDrawn } from '#lib/web.ts';
	import { beforeNavigate, goto } from '$app/navigation';
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import Legend from './Legend.svelte';
	import LinkList from './LinkList.svelte';
	import RelationshipWeb from './RelationshipWeb.svelte';
	import SideCard from './SideCard.svelte';

	interface Props {
		view: RelationshipView;
		/** The focus the address asks for and the page could not get, '' when it names none. */
		missed?: string | undefined;
		/** The stops that led to this web, oldest first. */
		trail?: Stop[];
	}

	let { view, missed, trail = [] }: Props = $props();

	const holds = (id: string) => view.nodes.some((n) => n.id === id);

	// View state only (ADR-030 D3): which node's card is shown, which web could not be had and which one is being
	// fetched. A choice assigns the first two; the next web sets them anew.
	let selected = $derived(missed !== undefined && holds(missed) ? missed : view.focus);
	let failed = $derived.by(() => {
		// read so that each web handed over clears a failure even when the address never missed one
		void view;
		return missed;
	});
	// Until the page hands over its web, or says that it could not be had. An object for each choice, so that a circle
	// chosen, left and chosen again counts once.
	let pending: { id: string } | undefined = $derived.by(() => {
		void view;
		void missed;
		return undefined;
	});

	const centre = $derived(view.nodes.find((n) => n.id === view.focus));
	const node = $derived(view.nodes.find((n) => n.id === selected) ?? view.nodes[0]);
	const status = $derived.by(() => {
		// nothing while a web is on its way: the last centre is old news, and a second failure is said anew
		if (pending) return '';
		const name = labelOf(view, view.focus);
		if (failed !== undefined) return notDrawn(holds(failed) ? labelOf(view, failed) : by === 'trail' ? stopName : undefined, name);
		return selected === view.focus ? `${name} is now in the centre.` : `Showing ${labelOf(view, selected)}.`;
	});

	/** Where a move was chosen: where it says that it failed, and where the reader goes when it succeeds, depend on it. */
	type By = 'address' | 'card' | 'circle' | 'question' | 'trail';

	// The browser's Back, a refresh or a typed address, until something on the screen is chosen.
	let by: By = $derived.by(() => {
		void view;
		void missed;
		return 'address';
	});
	const refusal = $derived(failed !== undefined && !pending ? status : undefined);
	// The name of the stop that could not be had: the web on the screen may not hold it.
	let stopName: string | undefined = $state();
	let card: SideCard | undefined = $state();
	// The web a question or a stop leads to, until it is on the screen. Not drawn, so no state.
	let arriving = takeArrival();
	// Whether the navigation about to begin is the one `move` asks for.
	let moving = false;

	// A circle leaves the reader in the web, which stands below cards of different heights on a phone: the page scrolls
	// by what the web would have moved. Not every browser holds it still by itself.
	let webArea: HTMLElement | undefined = $state();
	let inWeb = false;
	let stood: number | undefined;
	$effect.pre(() => {
		void [view, node, refusal];
		stood = inWeb ? webArea?.getBoundingClientRect().top : undefined;
	});
	$effect(() => {
		void [view, node, refusal];
		if (stood === undefined || !webArea) return;
		const top = webArea.getBoundingClientRect().top - stood;
		stood = undefined;
		if (top !== 0) scrollBy({ top, behavior: 'instant' });
	});

	const here = $derived<Stop>({ id: view.focus, label: labelOf(view, view.focus) });

	/** An entry with no web of its own, or the one in the centre, only shows its card. */
	function choose(id: string, from: By) {
		inWeb = from === 'circle';
		if (id !== view.focus && view.nodes.find((n) => n.id === id)?.focusable) {
			void move(id, onward(trail, here), from);
			return;
		}
		pending = undefined;
		selected = id;
		failed = undefined;
	}

	function goBack(index: number) {
		const stop = trail[index];
		inWeb = false;
		if (stop) void move(stop.id, backTo(trail, index), 'trail', stop.label);
	}

	/**
	 * Moves to the web around an entry once it is here, with the trail that led there. A circle whose web cannot be had
	 * shows its card; a question or a stop chosen in vain leaves the card, and so the page around it, as it was.
	 */
	async function move(id: string, stops: Stop[], from: By, name?: string) {
		if (id === pending?.id) return;
		const choice = { id };
		pending = choice;
		by = from;
		stopName = name;
		const answer = await webs.around(id);
		// another entry was chosen meanwhile, or the visitor left
		if (pending !== choice) return;
		if (answer.kind === 'view') {
			// The address may already ask for this web, when the page could not get it: a second stop there would make
			// Back seem stuck, so that stop is loaded again instead, with the trail it had.
			const again = id !== view.focus && page.url.searchParams.get('focus') === id;
			if (from !== 'circle') arriving = id;
			moving = true;
			await goto(resolve(`/?focus=${encodeURIComponent(id)}`), {
				reset: false,
				replace: again,
				refreshAll: again,
				state: again ? page.state : { trail: stops },
				persistState: true
			});
		} else {
			pending = undefined;
			if (from === 'circle') selected = id;
			failed = id;
		}
	}

	function openCard(slug: string) {
		const stops = selected === view.focus ? trail : onward(trail, here);
		void goto(resolve('/insects/[slug]', { slug }), { state: { trail: stops }, persistState: true });
	}

	// After a question or a stop the reader starts at the new card; a circle leaves them in the web.
	$effect(() => {
		const arrived = view.focus === arriving;
		arriving = undefined;
		if (arrived) card?.arrive();
	});

	beforeNavigate(() => {
		if (!moving) {
			pending = undefined;
			inWeb = false;
		}
		moving = false;
	});
</script>

<div class="home">
	<PageHeading
		title="Follow the thread"
		lead="Pick a question, or tap anything in the web."
	/>
	<!-- In the order of a phone (Pat): the card, its questions, then the web. A wide screen puts the web beside the card. -->
	{#if refusal && (by === 'address' || by === 'card')}<p class="told">{refusal}</p>{/if}
	<div class="columns">
		{#if node}
			<SideCard
				bind:this={card}
				{view}
				{node}
				depth={reading.depth}
				from={trail.at(-1)}
				onfollow={(id) => choose(id, 'card')}
				onopen={openCard}
			/>
		{/if}
		<div class="next">
			<Questions
				{view}
				depth={reading.depth}
				onfollow={(id) => choose(id, 'question')}
				pending={pending?.id}
				refused={by === 'question' && failed !== undefined && refusal ? { id: failed, says: refusal } : undefined}
			/>
			<SeenOne sightingUrl={centre?.sightingUrl ?? null} />
			<Trail
				{trail}
				current={here.label}
				onback={goBack}
				refused={by === 'trail' ? refusal : undefined}
			/>
		</div>
		<div class="web-area" bind:this={webArea}>
			<Panel label="Relationships">
				<div class="web-box">
					<div class="stage">
						<RelationshipWeb {view} selected={pending?.id ?? selected} onchoose={(id) => choose(id, 'circle')} />
					</div>
					<div class="foot">
						<Legend {view} />
						<p>The same links are listed below.</p>
						<p class={['said', { hidden: failed === undefined }]} role="status">{status}</p>
					</div>
				</div>
			</Panel>
		</div>
	</div>
	<LinkList {view} />
</div>

<style>
	.home {
		display: flex;
		flex-direction: column;
		gap: 1.5rem;
	}
	.told {
		margin: 0;
		font-weight: 600;
		line-height: 1.5;
	}
	.columns {
		display: grid;
		grid-template-columns: minmax(0, 1fr);
		gap: 1.5rem 1rem;
	}
	.next {
		display: flex;
		flex-direction: column;
		gap: 1.5rem;
		min-width: 0;
	}
	/* the panel fills the row, whichever of the two is taller */
	.web-area {
		display: grid;
		min-width: 0;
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
		top: calc(var(--bar-height) + 1rem);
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
			grid-template-areas:
				'web card'
				'next next';
		}
		.columns > :global(.card) {
			grid-area: card;
		}
		.next {
			grid-area: next;
		}
		.web-area {
			grid-area: web;
		}
	}
</style>
