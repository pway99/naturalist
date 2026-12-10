-- One-off: place the insect catalogue's unplaced ranks from EOL's tree (2026-12-10). Every insect page whose own rank
-- had no clade showed "not yet placed" on its tree-of-life row. Each placement below is the deepest clade on that rank's
-- EOL Dynamic Hierarchy lineage: a bookmark on a node of the lineage, or a between-rungs clade whose lower set holds
-- one, the nearest to the rank winning. The rank was matched to EOL by its scientific name and rank, one match each;
-- Vanessa cardui through EOL's name for it, Cynthia cardui (page 156096). Bagrada and Bagrada hilaris are not in EOL's
-- tree (DH 3.2): they are placed through our catalogue instead, by their family Pentatomidae, which EOL places in
-- Hemiptera (Pat, 2026-12-10). No clade is created.
--
-- What changes: placed_in on 36 rows that have none.
--   order           odonata                -> insecta
--   family          aeshnidae              -> insecta
--   family          andrenidae             -> anthophila
--   family          blattidae              -> blattodea
--   family          chrysomelidae          -> holometabola
--   family          chrysopidae            -> holometabola
--   family          cicadellidae           -> hemiptera
--   family          cleridae               -> holometabola
--   family          drosophilidae          -> holometabola
--   family          ectobiidae             -> blattodea
--   family          halictidae             -> anthophila
--   family          libellulidae           -> insecta
--   family          lygaeidae              -> hemiptera
--   family          pentatomidae           -> hemiptera
--   family          rhinotermitidae        -> termitoidae
--   genus           agraulis               -> papilionoidea
--   genus           anax                   -> insecta
--   genus           bagrada                -> hemiptera (via pentatomidae)
--   genus           blattella              -> blattodea
--   genus           libellula              -> insecta
--   genus           lygaeus                -> hemiptera
--   genus           papilio                -> papilionidae
--   genus           periplaneta            -> blattodea
--   species         agraulis-vanillae      -> papilionoidea
--   species         anax-junius            -> insecta
--   species         apis-mellifera         -> anthophila
--   species         bagrada-hilaris        -> hemiptera (via pentatomidae)
--   species         blattella-vaga         -> blattodea
--   species         colias-eurytheme       -> papilionoidea
--   species         hippodamia-convergens  -> holometabola
--   species         libellula-saturata     -> insecta
--   species         lygaeus-kalmii         -> hemiptera
--   species         papilio-glaucus        -> papilionidae
--   species         philanthus-gibbosus    -> apoidea
--   species         vanessa-cardui         -> papilionoidea
--   species         xylocopa-varipuncta    -> anthophila
-- A row not in the database, or one already placed, is left alone, so running it again changes nothing.
--
-- It is one DO block, so it is one statement and one transaction: it writes every placement or changes nothing. It is
-- not applied automatically; run it by hand against a database initialized before 2026-12-10. The standing test
-- database and new deployments get the same placements from the insects JSON.

DO $placements$
BEGIN
    UPDATE insect_order AS t
    SET placed_in = p.placed_in
    FROM (VALUES ('odonata', 'insecta')) AS p (name, placed_in)
    WHERE t.name = p.name
      AND t.placed_in IS NULL;
    UPDATE insect_family AS t
    SET placed_in = p.placed_in
    FROM (VALUES ('aeshnidae', 'insecta'),
                 ('andrenidae', 'anthophila'),
                 ('blattidae', 'blattodea'),
                 ('chrysomelidae', 'holometabola'),
                 ('chrysopidae', 'holometabola'),
                 ('cicadellidae', 'hemiptera'),
                 ('cleridae', 'holometabola'),
                 ('drosophilidae', 'holometabola'),
                 ('ectobiidae', 'blattodea'),
                 ('halictidae', 'anthophila'),
                 ('libellulidae', 'insecta'),
                 ('lygaeidae', 'hemiptera'),
                 ('pentatomidae', 'hemiptera'),
                 ('rhinotermitidae', 'termitoidae')) AS p (name, placed_in)
    WHERE t.name = p.name
      AND t.placed_in IS NULL;
    UPDATE insect_genus AS t
    SET placed_in = p.placed_in
    FROM (VALUES ('agraulis', 'papilionoidea'),
                 ('bagrada', 'hemiptera'),
                 ('anax', 'insecta'),
                 ('blattella', 'blattodea'),
                 ('libellula', 'insecta'),
                 ('lygaeus', 'hemiptera'),
                 ('papilio', 'papilionidae'),
                 ('periplaneta', 'blattodea')) AS p (name, placed_in)
    WHERE t.name = p.name
      AND t.placed_in IS NULL;
    UPDATE insect_species AS t
    SET placed_in = p.placed_in
    FROM (VALUES ('agraulis-vanillae', 'papilionoidea'),
                 ('anax-junius', 'insecta'),
                 ('apis-mellifera', 'anthophila'),
                 ('bagrada-hilaris', 'hemiptera'),
                 ('blattella-vaga', 'blattodea'),
                 ('colias-eurytheme', 'papilionoidea'),
                 ('hippodamia-convergens', 'holometabola'),
                 ('libellula-saturata', 'insecta'),
                 ('lygaeus-kalmii', 'hemiptera'),
                 ('papilio-glaucus', 'papilionidae'),
                 ('philanthus-gibbosus', 'apoidea'),
                 ('vanessa-cardui', 'papilionoidea'),
                 ('xylocopa-varipuncta', 'anthophila')) AS p (name, placed_in)
    WHERE t.name = p.name
      AND t.placed_in IS NULL;
END
$placements$;
