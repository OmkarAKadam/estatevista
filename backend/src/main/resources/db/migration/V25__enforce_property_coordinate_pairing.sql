-- Stage 4.1: preserve optional coordinates while rejecting half-set pairs.
-- Existing ranges (V5), precision (NUMERIC(10,7)), and textual address fields
-- are retained. No coordinates are invented, moved, or discarded.

DO $$
DECLARE
    offending_count BIGINT;
BEGIN
    SELECT count(*)
    INTO offending_count
    FROM properties
    WHERE (latitude IS NULL) <> (longitude IS NULL);

    IF offending_count > 0 THEN
        RAISE EXCEPTION
            'V25 cannot enforce paired coordinates: % property row(s) have exactly one coordinate. Remediate each row by supplying a verified latitude/longitude pair or clearing both to NULL; no value is invented or discarded.',
            offending_count;
    END IF;
END $$;

ALTER TABLE properties
    ADD CONSTRAINT ck_properties_coordinates_paired
    CHECK ((latitude IS NULL) = (longitude IS NULL));
