/**
 * @file JsonCodec.java
 * @brief Shared Jackson JSON serializer/deserializer configured for Spring Boot REST payloads.
 */
package com.linguaoptima.client.net;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.util.Collections;
import java.util.List;

/**
 * @brief Stateless utility wrapping a thread-safe Jackson ObjectMapper shared across Desktop and Mobile clients.
 */
public final class JsonCodec {
    private static final ObjectMapper MAPPER = createMapper();

    private JsonCodec() {
    }

    private static ObjectMapper createMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        mapper.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
        return mapper;
    }

    /**
     * @brief Returns shared configured ObjectMapper instance.
     * @return Thread-safe ObjectMapper.
     */
    public static ObjectMapper mapper() {
        return MAPPER;
    }

    /**
     * @brief Serializes an object to JSON string.
     * @param value Arbitrary DTO or payload.
     * @return UTF-8 JSON string.
     */
    public static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize JSON payload", e);
        }
    }

    /**
     * @brief Deserializes a JSON string into the specified class type.
     * @param json Source JSON string.
     * @param type Target Java class.
     * @return Parsed object of target type, or null if input is blank.
     */
    public static <T> T fromJson(String json, Class<T> type) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return MAPPER.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse JSON into " + type.getSimpleName(), e);
        }
    }

    /**
     * @brief Deserializes a JSON string into a generic TypeReference target.
     * @param json Source JSON string.
     * @param typeReference Target Jackson TypeReference.
     * @return Parsed typed object, or null if input is blank.
     */
    public static <T> T fromJson(String json, TypeReference<T> typeReference) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return MAPPER.readValue(json, typeReference);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse JSON payload", e);
        }
    }

    /**
     * @brief Deserializes a JSON array string into a strongly typed List.
     * @param json Source JSON array string.
     * @param elementType Element class inside the list.
     * @return Parsed typed list (empty list if json is blank or null).
     */
    public static <T> List<T> fromJsonList(String json, Class<T> elementType) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        try {
            JavaType listType = MAPPER.getTypeFactory().constructCollectionType(List.class, elementType);
            List<T> result = MAPPER.readValue(json, listType);
            return result != null ? result : Collections.emptyList();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse JSON list of " + elementType.getSimpleName(), e);
        }
    }
}
