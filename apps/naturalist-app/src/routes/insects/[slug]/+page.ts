import { loadInsectSpecies } from "#lib/api/index.ts";
import type { PageLoad } from "./$types";

export const load: PageLoad = ({ params, fetch }) => ({
    species: loadInsectSpecies(params.slug, fetch),
});
