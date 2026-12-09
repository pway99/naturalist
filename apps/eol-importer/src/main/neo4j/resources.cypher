// One row per Resource node whose id is in $ids.
UNWIND $ids AS i
MATCH (r:Resource) WHERE id(r) = i
RETURN id(r) AS node_id,
       r.resource_id AS resource_id,
       r.repository_id AS repository_id,
       r.name AS name,
       r.description AS description
