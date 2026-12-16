-- Photos schema: every stored photo, once. The row is keyed by its own UUID, and the bytes live in the image store, in
-- the photos space, under file_name. The journal, zones and the organism pages refer to a photo by this id and never
-- copy its bytes. owner_name is a soft cross-domain reference (the naturalists domain owns it), so it is a plain
-- column with NO FK. It is null only for a public catalogue photo, which the CHECK holds.

DROP TABLE IF EXISTS photo;

CREATE TABLE photo (
    id         UUID         PRIMARY KEY,
    owner_name VARCHAR(64),                    -- nullable soft ref to the naturalist's name, no FK
    added_on   TIMESTAMPTZ  NOT NULL,
    file_name  VARCHAR(255) NOT NULL,
    visibility VARCHAR(16)  NOT NULL,
    CONSTRAINT photo_owned_or_public CHECK (owner_name IS NOT NULL OR visibility = 'PUBLIC')
);
