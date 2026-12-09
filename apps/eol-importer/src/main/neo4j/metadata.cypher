// One row per MetaData node whose id is in $ids: the ids the traits pass met, so only metadata some Trait
// links to, found from the Trait end.
UNWIND $ids AS i
MATCH (m:MetaData) WHERE id(m) = i
RETURN id(m) AS node_id,
       m.eol_pk AS eol_pk,
       [(m)-[:predicate]->(x) | x.uri][0] AS predicate,
       [(m)-[:object_term]->(x) | x.uri][0] AS value_term,
       m.literal AS literal,
       m.measurement AS measurement,
       [(m)-[:units_term]->(x) | x.uri][0] AS units
