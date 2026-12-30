<script lang="ts">
	import PillSwitch from '#lib/components/shell/PillSwitch.svelte';
	import { DEPTHS, type Depth } from '#lib/depth.ts';

	let { depth = $bindable() }: { depth: Depth } = $props();

	const options = DEPTHS.map(({ key, label, ages }) => ({ value: key, label, hiddenHint: ages }));
</script>

<PillSwitch legend="Reading depth" {options} value={depth} onpick={(picked) => (depth = picked)} />
