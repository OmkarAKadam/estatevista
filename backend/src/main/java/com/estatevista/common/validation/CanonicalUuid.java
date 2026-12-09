package com.estatevista.common.validation;

import java.util.UUID;

/** Parses the hyphenated UUID representation used by API resource identifiers. */
public final class CanonicalUuid {

    private CanonicalUuid() {
    }

    public static UUID parse(String value) {
        UUID id = UUID.fromString(value);
        if (!id.toString().equalsIgnoreCase(value)) {
            throw new IllegalArgumentException("Invalid UUID representation");
        }
        return id;
    }
}
