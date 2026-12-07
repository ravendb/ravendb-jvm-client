package net.ravendb.client.documents.operations.AI;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.extensions.JsonExtensions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Port of the AnthropicSettings tests of C# SlowTests.Server.Documents.AI.AiAgent.AnthropicChatCompletionClientTests.
 */
public class AnthropicSettingsTest {

    private static final ObjectMapper MAPPER = JsonExtensions.getDefaultMapper();

    @ParameterizedTest
    @CsvSource(value = {
            "NULL, https://api.anthropic.com/v1/",
            "https://api.anthropic.com, https://api.anthropic.com/v1/",
            "https://api.anthropic.com/, https://api.anthropic.com/v1/",
            "https://api.anthropic.com/v1, https://api.anthropic.com/v1/",
            "https://proxy.example.com/anthropic/v1/, https://proxy.example.com/anthropic/v1/"
    }, nullValues = "NULL")
    public void endpoint_TheDocumentedBaseUrlGetsTheVersionSegment(String endpoint, String expected) {
        assertThat(new AnthropicSettings("k", "m", endpoint, null, null).getBaseEndpointUri())
                .isEqualTo(expected);
    }

    @Test
    public void enablePromptCache_ChangeIsAChange_AndIsSerialized() {
        AnthropicSettings before = new AnthropicSettings("k", "m");
        AnthropicSettings after = new AnthropicSettings("k", "m");
        after.setEnablePromptCache(false);

        assertThat(before.compare(after)).doesNotContain(AiSettingsCompareDifferences.None);

        ObjectNode json = MAPPER.valueToTree(after);
        assertThat(json.get("EnablePromptCache").isBoolean()).isTrue();
        assertThat(json.get("EnablePromptCache").asBoolean()).isFalse();
    }

    @Test
    public void apiVersion_ChangeIsAChange_AndIsSerializedOnlyWhenSet() {
        AnthropicSettings before = new AnthropicSettings("k", "m");
        AnthropicSettings after = new AnthropicSettings("k", "m");
        after.setApiVersion("2099-01-01");

        assertThat(before.compare(after)).doesNotContain(AiSettingsCompareDifferences.None);
        assertThat(MAPPER.valueToTree(after).get("ApiVersion").asText()).isEqualTo("2099-01-01");
        // C# checks AnthropicSettings.ToJson(), which leaves the property out; the Java client has no ToJson and sends
        // the settings through the conventions serializer, which writes it as null, as the C# client does over the wire
        assertThat(MAPPER.<ObjectNode>valueToTree(before).get("ApiVersion").isNull()).isTrue();
    }

    @Test
    public void testConnection_DeserializesAnthropicSettings_AndResolvesTheProvider() throws Exception {
        AnthropicSettings settings = MAPPER.readValue(
                "{\"ApiKey\":\"sk-ant-test\",\"Model\":\"claude-sonnet-4-5\",\"Endpoint\":\"https://api.anthropic.com/v1/\",\"MaxOutputTokens\":4096}",
                AnthropicSettings.class);

        assertThat(settings.getApiKey()).isEqualTo("sk-ant-test");
        assertThat(settings.getModel()).isEqualTo("claude-sonnet-4-5");
        assertThat(settings.getMaxOutputTokens()).isEqualTo(4096);

        AiConnectionString connectionString = new AiConnectionString();
        connectionString.setName("claude");
        connectionString.setModelType(AiModelType.Chat);
        connectionString.setAnthropicSettings(settings);

        assertThat(connectionString.getActiveProvider()).isEqualTo(AiConnectorType.Anthropic);
    }
}
