import { apiClient } from "./client";
import type { InsectSpeciesView, Problem } from "./index";

/** What the species card can be handed: the card, no species by that name, or a call that failed. */
export type SpeciesAnswer =
    | { kind: "card"; card: InsectSpeciesView }
    | { kind: "not-found" }
    | { kind: "failed"; problem?: Problem };

/** The species card for `slug`, as whoever is signed in sees it (the session cookie goes with the call). */
export async function loadInsectSpecies(
    slug: string,
    fetchFn?: typeof fetch,
): Promise<SpeciesAnswer> {
    try {
        const { data, error, response } = await apiClient(fetchFn).GET(
            "/api/v1/insects/species/{slug}",
            {
                params: { path: { slug } },
            },
        );
        if (data) return { kind: "card", card: data };
        if (response.status === 404) return { kind: "not-found" };
        return { kind: "failed", problem: error };
    } catch {
        return { kind: "failed" };
    }
}
