package com.valueresearch.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Reads expected texts/labels from per-module JSON files under testdata/ on the test classpath. */
public final class TestDataReader {

    private static final String BASE_PATH = "testdata/";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Map<String, JsonNode> CACHE = new ConcurrentHashMap<>();

    private TestDataReader() {
    }

    /** Returns the string at the dotted path (e.g. "header.title") in testdata/&lt;module&gt;.json. */
    public static String get(String module, String dottedPath) {
        JsonNode node = resolve(module, dottedPath);
        if (!node.isTextual()) {
            throw new IllegalStateException("Expected a string at '" + dottedPath + "' in "
                    + resourceName(module) + " but found " + node.getNodeType());
        }
        return node.asText();
    }

    /** Returns the array of strings at the dotted path in testdata/&lt;module&gt;.json. */
    public static List<String> getList(String module, String dottedPath) {
        JsonNode node = resolve(module, dottedPath);
        if (!node.isArray()) {
            throw new IllegalStateException("Expected an array at '" + dottedPath + "' in "
                    + resourceName(module) + " but found " + node.getNodeType());
        }
        List<String> values = new ArrayList<>();
        for (JsonNode item : node) {
            if (!item.isTextual()) {
                throw new IllegalStateException("Expected only strings in array '" + dottedPath + "' in "
                        + resourceName(module) + " but found " + item.getNodeType());
            }
            values.add(item.asText());
        }
        return values;
    }

    private static JsonNode resolve(String module, String dottedPath) {
        JsonNode node = load(module);
        for (String key : dottedPath.split("\\.", -1)) {
            node = node.get(key);
            if (node == null) {
                throw new IllegalStateException("Missing key '" + dottedPath + "' in " + resourceName(module));
            }
        }
        return node;
    }

    private static JsonNode load(String module) {
        if (module == null || !module.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalStateException("Invalid test data module name: " + module);
        }
        return CACHE.computeIfAbsent(module, TestDataReader::readFile);
    }

    private static JsonNode readFile(String module) {
        String resource = resourceName(module);
        try (InputStream in = TestDataReader.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Test data file not found on classpath: " + resource);
            }
            return MAPPER.readTree(in);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read or parse test data file: " + resource, e);
        }
    }

    private static String resourceName(String module) {
        return BASE_PATH + module + ".json";
    }
}
