/** The entry whose card another page's question leads to, until Explore opens on it. */
let awaited: string | undefined;

/**
 * Tells Explore that a question leads to `id`, so that it starts the reader at that card. Kept in memory and read
 * once: a refresh or the browser's Back never takes the reader there again.
 */
export function awaitArrival(id: string) {
	awaited = id;
}

/** The entry a question on another page led to, if one did. */
export function takeArrival(): string | undefined {
	const id = awaited;
	awaited = undefined;
	return id;
}
