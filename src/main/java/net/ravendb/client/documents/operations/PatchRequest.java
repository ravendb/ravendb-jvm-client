package net.ravendb.client.documents.operations;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import net.ravendb.client.extensions.JsonExtensions;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * An advanced patch request for a specified document (using JavaScript)
 */
public class PatchRequest {

    private String script;

    private Map<String, Object> values;

    /**
     * JavaScript function to use to patch a document
     * @return Patch script
     */
    public String getScript() {
        return script;
    }

    /**
     * JavaScript function to use to patch a document
     * @param script Sets the value
     */
    public void setScript(String script) {
        this.script = script;
    }

    /**
     * Additional arguments passed to JavaScript function from Script.
     * @return additional arguments
     */
    public Map<String, Object> getValues() {
        return values;
    }

    /**
     * Additional arguments passed to JavaScript function from Script.
     * @param values Sets patch arguments
     */
    public void setValues(Map<String, Object> values) {
        this.values = values;
    }

    public PatchRequest() {
        values = new HashMap<>();
    }

    public static PatchRequest forScript(String script) {
        PatchRequest request = new PatchRequest();
        request
                .setScript(script);

        return request;
    }

    public void serialize(JsonGenerator generator, ObjectMapper entityMapper) throws IOException {
        generator.writeStartObject();
        generator.writeStringField("Script", script);
        generator.writeFieldName("Values");
        Object valuesToWrite = entityMapper.isEnabled(SerializationFeature.WRITE_ENUMS_USING_INDEX)
                ? convertEnumsToNames(values, entityMapper)
                : values;
        entityMapper.writeValue(generator, valuesToWrite);
        generator.writeEndObject();
    }

    private static Object convertEnumsToNames(Object value, ObjectMapper entityMapper) {
        if (value instanceof Enum) {
            return JsonExtensions.enumToJsonNode(entityMapper, (Enum<?>) value);
        }

        if (value instanceof Map) {
            Map<Object, Object> converted = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                converted.put(entry.getKey(), convertEnumsToNames(entry.getValue(), entityMapper));
            }
            return converted;
        }

        if (value instanceof Object[]) {
            value = Arrays.asList((Object[]) value);
        }

        if (value instanceof Collection) {
            List<Object> converted = new ArrayList<>();
            for (Object item : (Collection<?>) value) {
                converted.add(convertEnumsToNames(item, entityMapper));
            }
            return converted;
        }

        return value;
    }
}
