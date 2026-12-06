package net.ravendb.client.documents.operations.AI;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.extensions.JsonExtensions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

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
        assertThat(MAPPER.<ObjectNode>valueToTree(before).has("ApiVersion")).isFalse();
    }

    @Test
    public void serializationWritesOnlyTheSetOptionalFields() {
        ObjectNode json = MAPPER.valueToTree(new AnthropicSettings("k", "m"));

        assertThat(json.get("ApiKey").asText()).isEqualTo("k");
        assertThat(json.get("Model").asText()).isEqualTo("m");
        for (String optional : Arrays.asList("Endpoint", "MaxOutputTokens", "ReasoningEffort", "EnablePromptCache", "ApiVersion", "BaseEndpointUri")) {
            assertThat(json.has(optional)).as(optional).isFalse();
        }
    }

    @Test
    public void serializationSkipsBlankOptionalStrings() {
        AnthropicSettings settings = new AnthropicSettings("k", "m", "", null, " ");
        settings.setApiVersion("\t");

        ObjectNode json = MAPPER.valueToTree(settings);

        for (String optional : Arrays.asList("Endpoint", "ReasoningEffort", "ApiVersion")) {
            assertThat(json.has(optional)).as(optional).isFalse();
        }
    }

    @Test
    public void compareReportsTheKindOfChange() {
        AnthropicSettings settings = new AnthropicSettings("k", "m", null, 100, "high");

        assertThat(settings.compare(new AnthropicSettings("k", "m", null, 100, "high")))
                .containsExactly(AiSettingsCompareDifferences.None);
        assertThat(settings.compare(new AnthropicSettings("other", "m", null, 100, "high")))
                .containsExactly(AiSettingsCompareDifferences.AuthenticationSettings);
        assertThat(settings.compare(new AnthropicSettings("k", "other", null, 100, "high")))
                .containsExactly(AiSettingsCompareDifferences.ModelArchitecture);
        assertThat(settings.compare(new AnthropicSettings("k", "m", null, 200, "high")))
                .containsExactly(AiSettingsCompareDifferences.EndpointConfiguration);
        assertThat(settings.compare(new AnthropicSettings("k", "m", null, 100, "low")))
                .containsExactly(AiSettingsCompareDifferences.EndpointConfiguration);
        assertThat(settings.compare(new OpenAiSettings("k", "https://api.openai.com/", "m")))
                .containsExactly(AiSettingsCompareDifferences.All);
    }

    @Test
    public void deserializesAnthropicSettings_AndResolvesTheProvider() throws Exception {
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
        assertThat(connectionString.validate()).isEmpty();

        AiConnectionString roundTripped = MAPPER.readValue(MAPPER.writeValueAsString(connectionString), AiConnectionString.class);
        assertThat(roundTripped.getAnthropicSettings().getModel()).isEqualTo("claude-sonnet-4-5");
        assertThat(roundTripped.getActiveProvider()).isEqualTo(AiConnectorType.Anthropic);
    }

    @Test
    public void validationRequiresApiKeyAndModelAndAPositiveMaxOutputTokens() {
        List<String> errors = new ArrayList<>();
        new AnthropicSettings(" ", null, null, 0, null).validateFields(errors);

        assertThat(errors).containsExactly(
                "Value of 'apiKey' field cannot be empty.",
                "Value of 'model' field cannot be empty.",
                "Value of 'maxOutputTokens' field must be positive.");
    }

    @Test
    public void anthropicCannotBeUsedForTextEmbeddings() {
        AiConnectionString connectionString = new AiConnectionString();
        connectionString.setName("claude");
        connectionString.setModelType(AiModelType.TextEmbeddings);
        connectionString.setAnthropicSettings(new AnthropicSettings("k", "m"));

        assertThat(connectionString.validate())
                .containsExactly("'Anthropic' does not support the 'TextEmbeddings' model type; it can only be used for 'Chat'.");
    }

    @Test
    public void noProviderErrorListsAnthropic() {
        AiConnectionString connectionString = new AiConnectionString();
        connectionString.setName("none");

        assertThat(connectionString.validate()).singleElement().asString().contains("anthropicSettings");
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, -1 })
    public void everyProviderRejectsNonPositiveEmbeddingsMaxConcurrentBatches(int value) {
        List<AbstractAiSettings> providers = Arrays.asList(
                new OpenAiSettings("k", "https://api.openai.com/", "m"),
                new AzureOpenAiSettings(),
                new OllamaSettings(),
                new EmbeddedSettings(),
                new GoogleSettings(),
                new HuggingFaceSettings("k", "m"),
                new MistralAiSettings(),
                new VertexSettings(),
                new AnthropicSettings("k", "m"));

        for (AbstractAiSettings provider : providers) {
            provider.setEmbeddingsMaxConcurrentBatches(value);
            List<String> errors = new ArrayList<>();
            provider.validateFields(errors);

            assertThat(errors).as(provider.getClass().getSimpleName())
                    .contains("Value of 'embeddingsMaxConcurrentBatches' field must be a positive number.");
        }

        List<String> errors = new ArrayList<>();
        EmbeddedSettings embedded = new EmbeddedSettings();
        embedded.setEmbeddingsMaxConcurrentBatches(1);
        embedded.validateFields(errors);
        assertThat(errors).isEmpty();
    }
}
