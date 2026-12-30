<script lang="ts" generics="T extends string">
	interface Option {
		value: T;
		label: string;
		/** A second, smaller line. */
		hint?: string;
		/** Read by a screen reader after the label, and not drawn. */
		hiddenHint?: string;
		/** Gives the option a coloured edge while it is not chosen. */
		marked?: boolean;
	}

	let {
		legend,
		options,
		value,
		onpick,
		onPanel = false
	}: {
		/** What the switch chooses, for a screen reader. */
		legend: string;
		options: readonly Option[];
		value: T | undefined;
		onpick: (value: T) => void;
		/** Whether it sits on the dark panel. */
		onPanel?: boolean;
	} = $props();

	const name = $props.id();
</script>

<!-- Native radios: the arrow keys and the one tab stop are the browser's. -->
<fieldset class={{ 'on-panel': onPanel }}>
	<legend>{legend}</legend>
	{#each options as option (option.value)}
		<label class={{ marked: option.marked }}>
			<input
				type="radio"
				{name}
				value={option.value}
				checked={option.value === value}
				onchange={() => onpick(option.value)}
			/>
			<span>{option.label}</span>
			{#if option.hint}<span class="hint">{option.hint}</span>{/if}
			{#if option.hiddenHint}<span class="hidden">{option.hiddenHint}</span>{/if}
		</label>
	{/each}
</fieldset>

<style>
	fieldset {
		--bar: var(--pill-bar);
		--text: var(--ink);
		--chosen: var(--ink);
		--chosen-text: var(--card);
		--mark: var(--defence);
		display: flex;
		flex-wrap: wrap;
		gap: 0.25rem;
		width: fit-content;
		min-width: 0;
		margin: 0;
		border: 0;
		/* not fully round: it still looks right when its options wrap */
		border-radius: 18px;
		background: var(--bar);
		padding: 0.25rem;
	}
	fieldset.on-panel {
		--bar: var(--panel-raised);
		--text: var(--panel-text);
		--chosen: var(--amber);
		--chosen-text: var(--ink);
		--mark: var(--panel-soft);
	}
	legend,
	input,
	.hidden {
		position: absolute;
		width: 1px;
		height: 1px;
		margin: 0;
		padding: 0;
		overflow: hidden;
		clip-path: inset(50%);
		white-space: nowrap;
	}
	label {
		position: relative;
		display: flex;
		flex-direction: column;
		align-items: center;
		justify-content: center;
		border: 2px solid transparent;
		border-radius: 14px;
		color: var(--text);
		padding: 0.3rem 0.8rem;
		font-size: 0.9rem;
		font-weight: 600;
		cursor: pointer;
	}
	label.marked {
		border-color: var(--mark);
	}
	label:has(input:checked) {
		background: var(--chosen);
		border-color: var(--chosen);
		color: var(--chosen-text);
	}
	label:has(input:focus-visible) {
		outline: 3px solid var(--focus);
		outline-offset: 2px;
	}
	.hint {
		font-size: 0.75rem;
		font-weight: 400;
	}
	@media (forced-colors: active) {
		label:has(input:checked) {
			border-color: Highlight;
		}
	}
</style>
