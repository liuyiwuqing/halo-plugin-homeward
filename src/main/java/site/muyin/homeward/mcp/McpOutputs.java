package site.muyin.homeward.mcp;

import java.util.Map;

import static site.muyin.homeward.mcp.McpSchemas.fields;
import static site.muyin.homeward.mcp.McpSchemas.object;

final class McpOutputs {
    private McpOutputs() {
    }

    static Map<String, Object> type(String type) {
        return Map.of("type", type);
    }

    static Map<String, Object> model(String strings, String integers, String numbers, String booleans) {
        var properties = fields();
        add(properties, strings, "string");
        add(properties, integers, "integer");
        add(properties, numbers, "number");
        add(properties, booleans, "boolean");
        return object(properties);
    }

    private static void add(Map<String, Object> properties, String names, String type) {
        if (!names.isBlank()) for (String name : names.split(" ")) properties.put(name, type(type));
    }

    static Map<String, Object> arrayOf(Map<String, Object> item) {
        return Map.of("type", "array", "items", item);
    }

    static Map<String, Object> pageOf(Map<String, Object> item) {
        return object(fields("page", type("integer"), "size", type("integer"), "total", type("integer"),
                "hasNext", type("boolean"), "hasPrevious", type("boolean"),
                "items", arrayOf(item)), "page", "size", "total", "hasNext", "hasPrevious", "items");
    }

    static Map<String, Object> caseVO() {
        var schema = model("name slug title personName gender birthDate missingDate missingLocation hometown "
                        + "coverImage physicalFeatures description contactName contactPhone sourceName sourceUrl "
                        + "publishedAt foundAt createdAt updatedAt",
                "missingAge currentAge priority", "", "");
        @SuppressWarnings("unchecked")
        var properties = (Map<String, Object>) schema.get("properties");
        properties.put("status", type("string"));
        properties.put("gallery", arrayOf(type("string")));
        return schema;
    }

    static Map<String, Object> application() {
        var schema = model("name personName missingDate missingLocation description applicantName relationship "
                        + "contact sourceUrl consentAt submittedAt updatedAt handler reviewNote draftName",
                "", "", "");
        @SuppressWarnings("unchecked")
        var properties = (Map<String, Object>) schema.get("properties");
        properties.put("status", type("string"));
        return schema;
    }

    static Map<String, Object> processingRecord() {
        return model("handler processNote processedAt", "", "", "legacy");
    }

    static Map<String, Object> clueVO() {
        var schema = model("name caseName caseSlug caseTitle submitterName contact content location ipHash "
                        + "userAgent handler processNote submittedAt updatedAt",
                "", "", "");
        @SuppressWarnings("unchecked")
        var properties = (Map<String, Object>) schema.get("properties");
        properties.put("status", type("string"));
        properties.put("processingHistory", arrayOf(processingRecord()));
        return schema;
    }

    static Map<String, Object> stats() {
        return model("", "totalCases publishedCases foundCases pendingClues", "", "");
    }
}
