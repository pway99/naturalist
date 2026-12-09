// One row per Term node whose id is in $ids, with its broader terms.
UNWIND $ids AS i
MATCH (t:Term) WHERE id(t) = i
RETURN id(t) AS node_id,
       t.uri AS uri,
       t.name AS label,
       t.type AS kind,
       [(t)-[:parent_term]->(x) | x.uri] AS parents
