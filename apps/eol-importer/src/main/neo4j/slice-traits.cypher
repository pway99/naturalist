// The ids of the Trait nodes on the pages in $pages, for the smoke test's slice. Page-first, so only for
// a few pages known to read cleanly; the full export takes its ids from a label scan instead.
UNWIND $pages AS page
MATCH (p:Page {page_id: page})-[:trait]->(t:Trait)
RETURN DISTINCT id(t) AS node_id
