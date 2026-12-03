package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.aether.core.json.Json;

class JsonTest {

    @Test
    void parsesUnicodeAndEscapes() {
        Json json = Json.parse("{\"name\":\"Äther \\\"Client\\\"\",\"lines\":[\"a\\nb\"]}");
        assertEquals("Äther \"Client\"", json.get("name").asString());
        assertEquals("a\nb", json.get("lines").at(0).asString());
        assertTrue(json.isObject());
    }

    @Test
    void roundTripsNestedDocuments() {
        Json source = Json.object()
                .put("schema", 1)
                .put("enabled", true)
                .put("nested", Json.object().put("value", 1.25))
                .put("list", Json.array().add("a").add("b"));
        Json parsed = Json.parse(source.write());
        assertEquals(source.write(), parsed.write());
        assertEquals(1.25, parsed.path("nested", "value").asDouble(0));
    }

    @Test
    void rejectsMalformedInput() {
        assertThrows(Json.JsonException.class, () -> Json.parse("{\"a\":1,}"));
        assertThrows(Json.JsonException.class, () -> Json.parse("{\"a\":1} trailing"));
        assertThrows(Json.JsonException.class, () -> Json.parse("{\"a\":1,\"a\":2}"));
        assertThrows(Json.JsonException.class, () -> Json.parse("{\"a\":01}"));
    }

    @Test
    void enforcesNestingDepth() {
        StringBuilder deep = new StringBuilder();
        for (int i = 0; i < 300; i++) deep.append('[');
        for (int i = 0; i < 300; i++) deep.append(']');
        assertThrows(Json.JsonException.class, () -> Json.parse(deep.toString()));
    }

    @Test
    void missingValuesAreNullAndSafe() {
        Json json = Json.parse("{\"a\":null}");
        assertTrue(json.get("a").isNull());
        assertTrue(json.get("missing").isNull());
        assertEquals("fallback", json.get("missing").asString("fallback"));
        assertEquals(7, json.get("missing").asInt(7));
        assertFalse(json.get("missing").isObject());
    }

    @Test
    void rejectsNonFiniteNumbers() {
        assertThrows(Json.JsonException.class, () -> Json.parse("{\"a\":1e999}"));
    }
}
