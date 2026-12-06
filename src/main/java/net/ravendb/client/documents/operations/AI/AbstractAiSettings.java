package net.ravendb.client.documents.operations.AI;

import java.util.EnumSet;
import java.util.List;

/**
 * Base class for all AI provider settings.
 */
public abstract class AbstractAiSettings {

    /**
     * Maximum number of query embedding batches that can be processed concurrently.
     * Allows users to override the database global value.
     */
    private Integer embeddingsMaxConcurrentBatches;

    public Integer getEmbeddingsMaxConcurrentBatches() {
        return embeddingsMaxConcurrentBatches;
    }

    public void setEmbeddingsMaxConcurrentBatches(Integer embeddingsMaxConcurrentBatches) {
        this.embeddingsMaxConcurrentBatches = embeddingsMaxConcurrentBatches;
    }

    /**
     * Validates provider-specific fields, adding messages to the supplied error list.
     * Overrides must call {@code super.validateFields(errors)}.
     *
     * @param errors List to collect validation error messages.
     */
    public void validateFields(List<String> errors) {
        if (embeddingsMaxConcurrentBatches != null && embeddingsMaxConcurrentBatches <= 0) {
            errors.add("Value of 'embeddingsMaxConcurrentBatches' field must be a positive number.");
        }
    }

    /**
     * Compares this settings instance with another to detect differences.
     *
     * @param other The other settings instance to compare with.
     * @return Flags indicating which settings differ.
     */
    public abstract EnumSet<AiSettingsCompareDifferences> compare(AbstractAiSettings other);
}
