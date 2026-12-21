/** The card colours, in turn down the list: a look, not a meaning. */
const COLOURS = ['#fbe1c4', '#dcebd2', '#e6dcf3', '#d6e6f2', '#f6d9d6'];

export function colourAt(index: number): string {
	return COLOURS[index % COLOURS.length] ?? '#fbe1c4';
}
