<script lang="ts">
	import { isPartial, type GraphNode, type RelationshipAnswer, type RelationshipQuestion, type RelationshipView } from '#lib/api/index.ts';
	import { plainClick } from '#lib/clicks.ts';
	import { kindClass } from '#lib/components/home/kinds.ts';
	import ConsoleMark from '#lib/components/shell/ConsoleMark.svelte';
	import type { Depth } from '#lib/depth.ts';
	import { NOT_ALL_HERE, NOT_EXPLORED, WATCH_ONE } from '#lib/invitations.ts';
	import { insectCardSlug } from '#lib/web.ts';
	import { resolve } from '$app/paths';
	import KindIcon from './KindIcon.svelte';

	interface Props {
		/** The web whose centre is asked about: the questions, their order and their words are the server's. */
		view: RelationshipView;
		depth: Depth;
		/** Moves to the web around an answer. */
		onfollow: (id: string) => void;
		/** The answer being fetched. */
		pending?: string | undefined;
		/** An answer whose web could not be had, and what to say of it. */
		refused?: { id: string; says: string } | undefined;
	}

	let { view, depth, onfollow, pending, refused }: Props = $props();

	const uid = $props.id();
	const centre = $derived(view.focus);
	const sightingUrl = $derived(view.nodes.find((node) => node.id === centre)?.sightingUrl);

	// View state only: which lists are open and which question was followed last. A new centre starts afresh.
	let opened: string[] = $derived.by(() => {
		void centre;
		return [];
	});
	let followed: string | undefined = $derived.by(() => {
		void centre;
		return undefined;
	});

	const nodeOf = (id: string) => view.nodes.find((node) => node.id === id);
	const answersOf = (question: RelationshipQuestion) =>
		question.answers.flatMap((answer) => {
			const node = nodeOf(answer.id);
			return node ? [{ answer, node, slug: insectCardSlug(node.url) }] : [];
		});
	const cards = $derived(
		view.questions.map((question) => {
			const answers = answersOf(question);
			const [first, ...others] = answers;
			return {
				question,
				answers,
				kind: first?.node.kind,
				/** The one answer, when there is no other and it can be a centre. */
				only: first && others.length === 0 && first.node.focusable ? first.node : undefined
			};
		})
	);

	const follow = (key: string, id: string) =>
		plainClick(() => {
			followed = key;
			onfollow(id);
		});
	const holds = (key: string, answers: { node: GraphNode }[], id: string | undefined) =>
		key === followed && answers.some(({ node }) => node.id === id);

	function toggle(key: string) {
		opened = opened.includes(key) ? opened.filter((open) => open !== key) : [...opened, key];
	}
</script>

<section class="questions" aria-labelledby="{uid}-heading">
	<h2 id="{uid}-heading">Where to next?</h2>
	{#if isPartial(view)}<p class="missing">{NOT_ALL_HERE}</p>{/if}
	{#if cards.length === 0 && !isPartial(view)}
		<p class="invitation">
			<span>{NOT_EXPLORED[depth]}</span>
			{#if sightingUrl}<span>{WATCH_ONE[depth]}</span>{/if}
		</p>
	{:else if cards.length > 0}
		<!-- Each card wears the colours of the kind it leads to (app.css). -->
		<div class="cards">
			{#each cards as { question, answers, kind, only } (question.key)}
				<div class={['card', kindClass(kind), { pending: holds(question.key, answers, pending) }]}>
					<div class="ask">
						<KindIcon {kind} />
						<h3>
							{#if only}
								<!-- Not preloaded: a refusal kept from a passing pointer would be handed to the next try. -->
								<a
									class="whole"
									href={resolve(`/?focus=${encodeURIComponent(only.id)}`)}
									data-sveltekit-preload-data="false"
									onclick={follow(question.key, only.id)}>{question.words[depth]}</a
								>
							{:else}
								<button
									class="whole"
									type="button"
									aria-expanded={opened.includes(question.key)}
									aria-controls="{uid}-{question.key}"
									onclick={() => toggle(question.key)}>{question.words[depth]}</button
								>
							{/if}
						</h3>
						<svg class={{ sign: true, open: opened.includes(question.key) }} viewBox="0 0 16 16" aria-hidden="true">
							<path d={only ? 'M3 8h10M9 4l4 4-4 4' : 'M3 6l5 5 5-5'} />
						</svg>
					</div>
					{#if !only}
						<div id="{uid}-{question.key}" class="answers" hidden={!opened.includes(question.key)}>
							{#if opened.includes(question.key)}
								{#if question.why}<p class="why">{question.why[depth]}</p>{/if}
								<ul>
									{#each answers as { answer, node, slug } (node.id)}
										<li>{@render reply(question.key, answer, node, slug)}</li>
									{/each}
								</ul>
							{/if}
						</div>
					{/if}
					{#if refused && holds(question.key, answers, refused.id)}
						<p class="refused">{refused.says}</p>
					{/if}
				</div>
			{/each}
		</div>
	{/if}
</section>

{#snippet reply(key: string, answer: RelationshipAnswer, node: GraphNode, slug: string | null)}
	{#if node.photo}
		<img src={`/photos/${node.photo}/tile`} alt="" loading="lazy" />
	{:else}
		<KindIcon kind={node.kind} />
	{/if}
	<div>
		<p class="name">
			{#if node.focusable}
				<a href={resolve(`/?focus=${encodeURIComponent(node.id)}`)} data-sveltekit-preload-data="false" onclick={follow(key, node.id)}>{node.label}</a>
			{:else if slug}
				<a href={resolve('/insects/[slug]', { slug })}>{node.label}</a>
			{:else if node.url}
				<!-- A console page, outside the client: a full page load. -->
				<a href={node.url} rel="external">{node.label} <ConsoleMark /></a>
			{:else}
				{node.label}
			{/if}
		</p>
		{#if !node.known && !isPartial(view)}<p class="aside">Not catalogued yet</p>{/if}
		{#if answer.why}<p>{answer.why[depth]}</p>{/if}
		{#if answer.inherited}<p class="aside">Inherited from {answer.inherited}.</p>{/if}
	</div>
{/snippet}

<style>
	h2 {
		font-family: var(--display-font);
		font-style: italic;
		font-size: 1.6rem;
		margin: 0 0 0.75rem;
	}
	.missing {
		margin: 0.75rem 0;
		font-weight: 600;
		line-height: 1.5;
	}
	.invitation {
		display: flex;
		flex-direction: column;
		gap: 0.35rem;
		margin: 0;
		border: 1px dashed var(--line);
		border-radius: 18px;
		padding: 1.1rem 1.25rem;
		line-height: 1.5;
	}
	/* Cards keep their own height: an opened one does not stretch its neighbours. */
	.cards {
		display: grid;
		grid-template-columns: repeat(3, minmax(0, 1fr));
		align-items: start;
		gap: 1rem;
	}
	.card {
		border: 2px solid transparent;
		border-radius: 18px;
		background: var(--kind-soft);
		color: var(--ink);
	}
	.card.pending {
		border-color: var(--kind-colour);
	}
	.ask {
		position: relative;
		display: flex;
		align-items: center;
		gap: 0.85rem;
		border-radius: 16px;
		padding: 1.1rem 1.15rem;
	}
	h3 {
		flex: 1;
		font-family: var(--display-font);
		font-size: 1.2rem;
		line-height: 1.25;
		margin: 0;
	}
	/* The question's own box covers its card's head, so all of it can be pressed. */
	.whole {
		border: 0;
		background: none;
		color: inherit;
		padding: 0;
		font: inherit;
		text-align: left;
		text-decoration: none;
		cursor: pointer;
	}
	.whole::after {
		content: '';
		position: absolute;
		inset: 0;
	}
	.whole:focus-visible {
		outline: none;
	}
	.ask:has(.whole:focus-visible) {
		outline: 3px solid var(--focus);
		outline-offset: 2px;
	}
	.ask:hover .whole {
		text-decoration: underline;
		text-underline-offset: 3px;
	}
	.sign {
		flex: none;
		width: 1rem;
	}
	.sign.open {
		transform: scaleY(-1);
	}
	.sign path {
		fill: none;
		stroke: var(--ink);
		stroke-width: 2;
		stroke-linecap: round;
		stroke-linejoin: round;
	}
	.answers {
		padding: 0 1.15rem 1.15rem;
	}
	p {
		margin: 0;
		line-height: 1.5;
		white-space: pre-line;
	}
	ul {
		display: flex;
		flex-direction: column;
		gap: 0.5rem;
		list-style: none;
		margin: 0;
		padding: 0;
	}
	.why {
		margin-bottom: 0.85rem;
	}
	li {
		display: flex;
		align-items: flex-start;
		gap: 0.75rem;
		border-radius: 12px;
		background: var(--card);
		padding: 0.6rem 0.75rem;
	}
	li > div {
		min-width: 0;
		flex: 1;
	}
	li img {
		flex: none;
		width: 3.5rem;
		height: 3.5rem;
		border-radius: 8px;
		object-fit: cover;
	}
	.name {
		font-weight: 600;
	}
	.name a {
		display: inline-block;
		min-height: 1.75rem;
		line-height: 1.75rem;
	}
	.aside {
		font-style: italic;
		color: var(--ink-soft);
	}
	.refused {
		border-top: 1px solid var(--line);
		margin: 0 1.15rem;
		padding: 0.75rem 0 1rem;
		font-weight: 600;
	}
	@media (max-width: 52rem) {
		.cards {
			grid-template-columns: 1fr;
		}
	}
</style>
