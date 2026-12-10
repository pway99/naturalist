-- One-off: add UC IPM's "Bagrada Bug in Agriculture" page to the library and associate it with the species Bagrada
-- hilaris, whose description is still pending (2026-12-10). The citation is the source a description of the bagrada
-- bug can cite.
--
-- What changes: one citation row (uc-ipm-bagrada-bug-agriculture) and one citation_association row. A citation or
-- association already present is left alone, so running it again changes nothing.
--
-- It is one DO block, so it is one statement and one transaction. It is not applied automatically; run it by hand
-- against a database initialized before 2026-12-10. The standing test database and new deployments get the same rows
-- from the library JSON.

DO $citation$
BEGIN
    INSERT INTO citation (name, kind, title, author, year, last_modified,
                          authority_source_id, authority_source_display_name, authority_url)
    SELECT 'uc-ipm-bagrada-bug-agriculture', 'ONLINE_SOURCE', 'Bagrada Bug in Agriculture',
           'Natwick, Palumbo & Dara', 2013, NULL,
           'uc-ipm', 'UC Statewide IPM Program',
           'https://ipm.ucanr.edu/Invasive-and-Exotic-Pests/Bagrada-bug/Bagrada-Bug-in-Agriculture/'
    WHERE NOT EXISTS (SELECT 1 FROM citation WHERE name = 'uc-ipm-bagrada-bug-agriculture');

    INSERT INTO citation_association (id, citation_id, subject_domain, subject_rank, subject_name, note)
    SELECT '01a260b0-5085-7c27-8e16-4f9886630711', c.id, 'insects', 'SPECIES', 'bagrada-hilaris',
           'UC IPM''s extension page on Bagrada hilaris: identification, life cycle, host range, damage and spread in '
               || 'California and Arizona. Text updated September 2013; its pesticide list is dated (chlorpyrifos is '
               || 'banned in California since 2020).'
    FROM citation c
    WHERE c.name = 'uc-ipm-bagrada-bug-agriculture'
      AND NOT EXISTS (SELECT 1 FROM citation_association WHERE id = '01a260b0-5085-7c27-8e16-4f9886630711');
END
$citation$;
