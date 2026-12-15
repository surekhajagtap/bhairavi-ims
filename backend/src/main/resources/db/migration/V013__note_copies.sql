-- Owner, 14 Dec 2026: the investment note is saved when first made after approval and never changes afterwards
-- (stored_file doc types NOTE_ENGLISH / NOTE_MARATHI, linked to the investment). A correction is a new version with a
-- reason; old versions are kept. sha256 lets anyone check later that a stored copy is unchanged.
ALTER TABLE stored_file ADD COLUMN sha256 varchar(64);
