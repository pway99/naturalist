/** An entry the visitor stood at. The label is kept, because the web shown later may not hold it. */
export interface Stop {
	id: string;
	label: string;
}

const LONGEST = 20;

/** The trail after moving on from `from`: the last 20 stops, oldest first. A place may come twice. */
export function onward(trail: Stop[], from: Stop): Stop[] {
	return [...trail, from].slice(-LONGEST);
}

/** The trail after going back to the stop at `index`: the stops before it. */
export function backTo(trail: Stop[], index: number): Stop[] {
	return trail.slice(0, index);
}
