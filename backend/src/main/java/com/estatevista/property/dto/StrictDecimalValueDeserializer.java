package com.estatevista.property.dto;

import java.math.BigDecimal;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/**
 * Coordinate numbers must be actual finite JSON numbers, not strings, booleans,
 * objects, arrays, NaN, or infinity. Jackson's normal BigDecimal binding would
 * otherwise coerce numeric strings. Null remains a valid absent/cleared value
 * and is handled by Jackson before this deserializer is called.
 */
public final class StrictDecimalValueDeserializer extends ValueDeserializer<BigDecimal> {

    @Override
    public BigDecimal deserialize(JsonParser parser, DeserializationContext context) throws JacksonException {
        JsonToken token = parser.currentToken();
        if (token != JsonToken.VALUE_NUMBER_INT && token != JsonToken.VALUE_NUMBER_FLOAT) {
            throw DatabindException.from(parser, "must be a JSON number");
        }
        try {
            return parser.getDecimalValue();
        } catch (JacksonException exception) {
            throw DatabindException.from(parser, "must be a finite JSON number", exception);
        } catch (RuntimeException exception) {
            throw DatabindException.from(parser, "must be a finite JSON number", exception);
        }
    }
}
