package net.ravendb.client.documents.operations.AI;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.apache.commons.lang3.StringUtils;

import java.net.URI;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;

/**
 * Settings for Anthropic's native Claude API (the Messages API). Chat model type only.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class AnthropicSettings extends AbstractAiSettings implements IAiSettings {

    /**
     * The default Anthropic API endpoint.
     */
    private static final String DEFAULT_ENDPOINT = "https://api.anthropic.com/v1/";

    // The documented base URL has no version segment; the Messages API is served under v1/.
    private static final URI ANTHROPIC_BASE_URI = URI.create("https://api.anthropic.com/");

    /**
     * The Anthropic API key (sent as the {@code x-api-key} header).
     */
    private String apiKey;

    /**
     * The Claude model id.
     */
    private String model;

    /**
     * The API endpoint. Optional - defaults to {@code https://api.anthropic.com/v1/}.
     */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = BlankStringFilter.class)
    private String endpoint;

    /**
     * The output-token cap per request (required by the Messages API); when null, the server applies its default (16000).
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer maxOutputTokens;

    /**
     * How much reasoning the model should do before answering. When not set, no reasoning configuration is sent
     * and the model applies its own default.
     * <p>
     * The levels are {@code low}, {@code medium}, {@code high}, {@code xhigh} and {@code max}; not every model supports
     * all of them, and a model without effort support rejects the request. The value is trimmed and sent in lowercase
     * without further validation, so a new provider value can be used without waiting for a RavenDB release.
     */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = BlankStringFilter.class)
    private String reasoningEffort;

    /**
     * Enables prompt caching for AI agents and GenAI tasks. Anthropic bills a cache write above the normal input price and a
     * cache read well below it, so caching pays off only when the same prompt is sent again within the cache lifetime: the turns
     * of an agent conversation, or a GenAI task whose query tools the model calls. A GenAI task without query tools sends each
     * document once, so caching would only add the write cost.
     * When {@code null}, caching is enabled for AI agents and for GenAI tasks with query tools, and disabled for other GenAI tasks.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean enablePromptCache;

    /**
     * The Anthropic API version, sent as the {@code anthropic-version} header. Optional - the server defaults to {@code 2023-06-01}.
     */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = BlankStringFilter.class)
    private String apiVersion;

    public AnthropicSettings() {
        // deserialization
    }

    public AnthropicSettings(String apiKey, String model) {
        this(apiKey, model, null, null, null);
    }

    public AnthropicSettings(String apiKey, String model, String endpoint, Integer maxOutputTokens, String reasoningEffort) {
        this.apiKey = apiKey;
        this.model = model;
        this.endpoint = endpoint;
        this.maxOutputTokens = maxOutputTokens;
        this.reasoningEffort = reasoningEffort;
    }

    @Override
    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    @Override
    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    @Override
    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public Integer getMaxOutputTokens() {
        return maxOutputTokens;
    }

    public void setMaxOutputTokens(Integer maxOutputTokens) {
        this.maxOutputTokens = maxOutputTokens;
    }

    public String getReasoningEffort() {
        return reasoningEffort;
    }

    public void setReasoningEffort(String reasoningEffort) {
        this.reasoningEffort = reasoningEffort;
    }

    @Override
    public Boolean getEnablePromptCache() {
        return enablePromptCache;
    }

    public void setEnablePromptCache(Boolean enablePromptCache) {
        this.enablePromptCache = enablePromptCache;
    }

    public String getApiVersion() {
        return apiVersion;
    }

    public void setApiVersion(String apiVersion) {
        this.apiVersion = apiVersion;
    }

    /**
     * Returns the base endpoint URI, ending with a slash. Falls back to the default endpoint when none is set,
     * and appends the {@code v1/} segment to the documented base URL ({@code https://api.anthropic.com/}).
     */
    @Override
    @JsonIgnore
    public String getBaseEndpointUri() {
        String uri = StringUtils.isBlank(endpoint) ? DEFAULT_ENDPOINT : endpoint;
        if (!uri.endsWith("/")) {
            uri += "/";
        }

        URI parsed = URI.create(uri);
        return parsed.equals(ANTHROPIC_BASE_URI) ? parsed.resolve("v1/").toString() : parsed.toString();
    }

    @Override
    public void validateFields(List<String> errors) {
        super.validateFields(errors);

        if (StringUtils.isBlank(apiKey)) {
            errors.add("Value of 'apiKey' field cannot be empty.");
        }

        if (StringUtils.isBlank(model)) {
            errors.add("Value of 'model' field cannot be empty.");
        }

        if (maxOutputTokens != null && maxOutputTokens <= 0) {
            errors.add("Value of 'maxOutputTokens' field must be positive.");
        }
    }

    @Override
    public EnumSet<AiSettingsCompareDifferences> compare(AbstractAiSettings other) {
        if (!(other instanceof AnthropicSettings)) {
            return EnumSet.of(AiSettingsCompareDifferences.All);
        }

        AnthropicSettings otherSettings = (AnthropicSettings) other;
        EnumSet<AiSettingsCompareDifferences> diff = EnumSet.noneOf(AiSettingsCompareDifferences.class);

        if (!Objects.equals(apiKey, otherSettings.apiKey)) {
            diff.add(AiSettingsCompareDifferences.AuthenticationSettings);
        }

        if (!Objects.equals(model, otherSettings.model)) {
            diff.add(AiSettingsCompareDifferences.ModelArchitecture);
        }

        if (!Objects.equals(endpoint, otherSettings.endpoint)
                || !Objects.equals(maxOutputTokens, otherSettings.maxOutputTokens)
                || !Objects.equals(reasoningEffort, otherSettings.reasoningEffort)
                || !Objects.equals(enablePromptCache, otherSettings.enablePromptCache)
                || !Objects.equals(apiVersion, otherSettings.apiVersion)) {
            diff.add(AiSettingsCompareDifferences.EndpointConfiguration);
        }

        if (diff.isEmpty()) {
            diff.add(AiSettingsCompareDifferences.None);
        }

        return diff;
    }

    /**
     * Leaves out null, empty and whitespace-only strings, like the C# ToJson (string.IsNullOrWhiteSpace).
     */
    private static final class BlankStringFilter {
        @Override
        public boolean equals(Object value) {
            return value == null || (value instanceof String && StringUtils.isBlank((String) value));
        }

        @Override
        public int hashCode() {
            return 0;
        }
    }
}
