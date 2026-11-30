package net.ravendb.client.documents.operations.AI;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.documents.operations.AI.agents.AiAgentToolQuery;
import net.ravendb.client.documents.operations.AI.agents.AiAgentToolQueryOptions;
import net.ravendb.client.extensions.JsonExtensions;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Port of the Node.js GenAiConfigurationTest (serialization and identifier generation).
 * Serialization uses the same mapper AddGenAiOperation uses to build the request body.
 */
public class GenAiConfigurationTest {

    private static ObjectNode serialize(GenAiConfiguration config) {
        ObjectMapper mapper = JsonExtensions.getDefaultMapper();
        return mapper.valueToTree(config);
    }

    @Test
    public void shouldSerializeAllPropertiesWithPascalCase() {
        GenAiConfiguration config = createValidConfiguration();
        config.setMaxConcurrency(8);
        config.setEnableTracing(true);
        config.setExpirationInSec(3600);

        ObjectNode json = serialize(config);

        assertThat(json.get("Name").asText()).isEqualTo(config.getName());
        assertThat(json.get("Collection").asText()).isEqualTo(config.getCollection());
        assertThat(json.get("Identifier").asText()).isEqualTo(config.getIdentifier());
        assertThat(json.get("Prompt").asText()).isEqualTo(config.getPrompt());
        assertThat(json.get("SampleObject").asText()).isEqualTo(config.getSampleObject());
        assertThat(json.get("UpdateScript").asText()).isEqualTo(config.getUpdateScript());
        assertThat(json.get("MaxConcurrency").isInt()).isTrue();
        assertThat(json.get("MaxConcurrency").asInt()).isEqualTo(8);
        assertThat(json.get("EnableTracing").isBoolean()).isTrue();
        assertThat(json.get("EnableTracing").asBoolean()).isTrue();
        assertThat(json.get("ExpirationInSec").isInt()).isTrue();
        assertThat(json.get("ExpirationInSec").asInt()).isEqualTo(3600);
        assertThat(json.get("EtlType").asText()).isEqualTo("GenAi");
        assertThat(json.get("GenAiTransformation").isObject()).isTrue();
        assertThat(json.get("GenAiTransformation").get("Script").asText()).isEqualTo("ai.genContext({ test: 'data' });");
        assertThat(json.get("Transforms").isArray()).isTrue();
    }

    @Test
    public void shouldPopulateTransformsArrayFromGenAiTransformation() {
        GenAiConfiguration config = createValidConfiguration();

        ObjectNode json = serialize(config);

        JsonNode transforms = json.get("Transforms");
        assertThat(transforms.isArray()).isTrue();
        assertThat(transforms.size()).isEqualTo(1);
        assertThat(transforms.get(0).get("Name").asText()).isEqualTo("GenAi-transform-script");
        assertThat(transforms.get(0).get("Collections").get(0).asText()).isEqualTo(config.getCollection());
    }

    @Test
    public void shouldSerializeQueriesArray() {
        GenAiConfiguration config = createValidConfiguration();
        AiAgentToolQuery query = new AiAgentToolQuery();
        query.setName("TestQuery");
        query.setDescription("Test query description");
        query.setQuery("from Products where Category = $category");
        query.setParametersSchema("{\"type\":\"object\"}");
        config.setQueries(Collections.singletonList(query));

        ObjectNode json = serialize(config);

        JsonNode queries = json.get("Queries");
        assertThat(queries.isArray()).isTrue();
        assertThat(queries.size()).isEqualTo(1);
        assertThat(queries.get(0).get("Name").asText()).isEqualTo("TestQuery");
        assertThat(queries.get(0).get("Description").asText()).isEqualTo("Test query description");
        assertThat(queries.get(0).get("Query").asText()).isEqualTo("from Products where Category = $category");
        assertThat(queries.get(0).get("ParametersSchema").asText()).isEqualTo("{\"type\":\"object\"}");
    }

    @Test
    public void shouldSerializeQueryOptionsWithPascalCase() {
        GenAiConfiguration config = createValidConfiguration();
        AiAgentToolQuery query = new AiAgentToolQuery();
        query.setName("TestQuery");
        query.setDescription("Test");
        query.setQuery("from Products");
        AiAgentToolQueryOptions options = new AiAgentToolQueryOptions();
        options.setAllowModelQueries(true);
        options.setAddToInitialContext(false);
        query.setOptions(options);
        config.setQueries(Collections.singletonList(query));

        ObjectNode json = serialize(config);

        JsonNode jsonOptions = json.get("Queries").get(0).get("Options");
        assertThat(jsonOptions.isObject()).isTrue();
        assertThat(jsonOptions.get("AllowModelQueries").isBoolean()).isTrue();
        assertThat(jsonOptions.get("AllowModelQueries").asBoolean()).isTrue();
        assertThat(jsonOptions.get("AddToInitialContext").isBoolean()).isTrue();
        assertThat(jsonOptions.get("AddToInitialContext").asBoolean()).isFalse();
    }

    @Test
    public void shouldHandleNullQueriesArray() {
        GenAiConfiguration config = createValidConfiguration();
        config.setQueries(null);

        ObjectNode json = serialize(config);

        assertThat(json.has("Queries")).isTrue();
        assertThat(json.get("Queries").isNull()).isTrue();
    }

    @Test
    public void shouldGenerateIdentifierFromName() {
        GenAiConfiguration config = new GenAiConfiguration();
        config.setName("My Product Task");
        assertThat(config.generateIdentifier()).isEqualTo("my-product-task");
    }

    private static GenAiConfiguration createValidConfiguration() {
        GenAiConfiguration config = new GenAiConfiguration();
        config.setName("TestTask");
        config.setCollection("Products");
        config.setIdentifier("test-task");
        config.setPrompt("Test prompt");
        config.setSampleObject("{\"result\":\"string\"}");
        config.setUpdateScript("function update(doc, result) { return doc; }");
        config.setGenAiTransformation(createValidTransformation());
        return config;
    }

    private static GenAiTransformation createValidTransformation() {
        GenAiTransformation transformation = new GenAiTransformation();
        transformation.setScript("ai.genContext({ test: 'data' });");
        return transformation;
    }
}
