/**
 * The molfile at `url`, or null when there is none to draw: the compound has no model, the call failed, or the
 * answer is a page (a redirect to sign in) rather than a molecule.
 */
export async function loadStructure(url: string, fetchFn: typeof fetch = globalThis.fetch): Promise<string | null> {
	try {
		const response = await fetchFn(url);
		return response.ok && !response.redirected ? await response.text() : null;
	} catch {
		return null;
	}
}
