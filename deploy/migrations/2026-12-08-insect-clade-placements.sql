-- One-off: write the insect clade placements that the insects console's InsectCladeAnchors.OVERRIDE map used to hold
-- (2026-12-08, clades finish step 2). The console now anchors a page's tree-of-life trail on the deepest placed_in
-- across the lineage, so the placements live in the data instead of a controller map.
--
-- What changes: placed_in on nine insect_genus rows, each set to the deepest clade the genus belongs to.
--   andrena        holometabola -> anthophila
--   apis           NULL         -> anthophila
--   battus         papilionidae -> troidini
--   colias         lepidoptera  -> papilionoidea
--   halictus       holometabola -> anthophila
--   philanthus     NULL         -> apoidea
--   reticulitermes NULL         -> termitoidae
--   vanessa        lepidoptera  -> papilionoidea
--   xylocopa       NULL         -> anthophila
-- The other placements the map held (drosophila, drosophila-melanogaster, drosophila-funebris, the papilionidae
-- family, and the orders blattodea, hemiptera and lepidoptera) are already in the data. A genus that is not in the
-- database is skipped. Running it again changes nothing: each UPDATE only touches a row whose placed_in differs.
--
-- It is one DO block, so it is one statement and one transaction: it either writes every placement or changes
-- nothing, with or without psql's --single-transaction. It is not applied automatically; run it by hand against the
-- hosted database. The standing test database gets the same placements from the seeder, which reads the insects JSON.

DO $placements$
BEGIN
    UPDATE insect_genus AS g
    SET placed_in = p.placed_in
    FROM (VALUES ('andrena', 'anthophila'),
                 ('apis', 'anthophila'),
                 ('battus', 'troidini'),
                 ('colias', 'papilionoidea'),
                 ('halictus', 'anthophila'),
                 ('philanthus', 'apoidea'),
                 ('reticulitermes', 'termitoidae'),
                 ('vanessa', 'papilionoidea'),
                 ('xylocopa', 'anthophila')) AS p (name, placed_in)
    WHERE g.name = p.name
      AND g.placed_in IS DISTINCT FROM p.placed_in;
END
$placements$;
