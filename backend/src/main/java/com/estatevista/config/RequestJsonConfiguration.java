package com.estatevista.config;

import static tools.jackson.databind.cfg.CoercionAction.Fail;
import static tools.jackson.databind.cfg.CoercionInputShape.Boolean;
import static tools.jackson.databind.cfg.CoercionInputShape.EmptyString;
import static tools.jackson.databind.cfg.CoercionInputShape.Float;
import static tools.jackson.databind.cfg.CoercionInputShape.Integer;
import static tools.jackson.databind.cfg.CoercionInputShape.String;

import java.util.UUID;

import com.estatevista.common.validation.CanonicalUuid;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.deser.jdk.StringDeserializer;
import tools.jackson.databind.deser.std.StdScalarDeserializer;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.type.LogicalType;

@Configuration(proxyBeanMethods = false)
class RequestJsonConfiguration {

    @Bean
    JsonMapperBuilderCustomizer strictJsonInput() {
        return builder -> builder
                .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                .withCoercionConfig(LogicalType.Textual, config -> config
                        .setCoercion(Integer, Fail).setCoercion(Float, Fail).setCoercion(Boolean, Fail))
                .withCoercionConfig(LogicalType.Integer, config -> config
                        .setAcceptBlankAsEmpty(false).setCoercion(EmptyString, Fail)
                        .setCoercion(String, Fail).setCoercion(Float, Fail).setCoercion(Boolean, Fail))
                .withCoercionConfig(LogicalType.Float, config -> config
                        .setAcceptBlankAsEmpty(false).setCoercion(EmptyString, Fail)
                        .setCoercion(String, Fail).setCoercion(Boolean, Fail))
                .withCoercionConfig(LogicalType.Boolean, config -> config
                        .setAcceptBlankAsEmpty(false).setCoercion(EmptyString, Fail)
                        .setCoercion(String, Fail).setCoercion(Integer, Fail))
                .addModule(new SimpleModule()
                        .addDeserializer(String.class, new PostgresTextDeserializer())
                        .addDeserializer(UUID.class, new CanonicalUuidDeserializer()));
    }

    private static final class PostgresTextDeserializer extends StringDeserializer {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            String value = super.deserialize(parser, context);
            if (value != null && value.indexOf('\0') >= 0) {
                return context.reportInputMismatch(String.class, "Text cannot contain a null character");
            }
            return value;
        }
    }

    private static final class CanonicalUuidDeserializer extends StdScalarDeserializer<UUID> {
        private CanonicalUuidDeserializer() {
            super(UUID.class);
        }

        @Override
        public UUID deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.hasToken(JsonToken.VALUE_STRING)) {
                try {
                    return CanonicalUuid.parse(parser.getString());
                } catch (IllegalArgumentException exception) {
                    return context.reportInputMismatch(UUID.class, "Expected a hyphenated UUID");
                }
            }
            return context.reportInputMismatch(UUID.class, "Expected a UUID string");
        }
    }
}
