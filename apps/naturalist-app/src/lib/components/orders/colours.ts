/** The card colours, in turn down the list: a look, not a meaning. */
const COLOURS = ['var(--apricot)', 'var(--green)', 'var(--lilac)', 'var(--sky)', 'var(--rose)'];

export function colourAt(index: number): string {
	return COLOURS[index % COLOURS.length] ?? 'var(--apricot)';
}
