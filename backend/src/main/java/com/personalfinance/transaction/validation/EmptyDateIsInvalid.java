package com.personalfinance.transaction.validation;

import java.time.LocalDate;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.ext.javatime.deser.LocalDateDeserializer;

/**
 * For an optional date whose absence has a meaning. Jackson reads an empty string as null; here it becomes a date
 * that {@link SupportedDate} refuses, so the answer is 400 on the field.
 */
public final class EmptyDateIsInvalid extends StdDeserializer<LocalDate> {

    EmptyDateIsInvalid() {
        super(LocalDate.class);
    }

    @Override
    public LocalDate deserialize(JsonParser parser, DeserializationContext context) {
        if (parser.hasToken(JsonToken.VALUE_STRING) && parser.getString().isBlank()) {
            return LocalDate.MIN;
        }
        return LocalDateDeserializer.INSTANCE.deserialize(parser, context);
    }
}
