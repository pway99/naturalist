/**
 * A handler for a real link that the client follows its own way. A click with a modifier key is the browser's (a new tab,
 * a download); the second click of a double click does nothing, since the first has already set out.
 */
export function plainClick(follow: () => unknown): (event: MouseEvent) => void {
	return (event) => {
		if (event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
		event.preventDefault();
		if (event.detail < 2) follow();
	};
}
