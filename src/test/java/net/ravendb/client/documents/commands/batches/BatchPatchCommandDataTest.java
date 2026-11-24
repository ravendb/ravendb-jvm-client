package net.ravendb.client.documents.commands.batches;

import net.ravendb.client.documents.operations.PatchRequest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class BatchPatchCommandDataTest {

    @Test
    public void shouldRejectDuplicateDocumentIds() {
        PatchRequest patch = PatchRequest.forScript("this.name = 'test';");

        assertThatThrownBy(() -> new BatchPatchCommandData(patch, null, "companies/1", "companies/1"))
                .hasMessageContaining("item with the same ID was already added");
    }

    @Test
    public void shouldRejectDuplicateIdsCaseInsensitively() {
        PatchRequest patch = PatchRequest.forScript("this.name = 'test';");

        assertThatThrownBy(() -> new BatchPatchCommandData(patch, null, "companies/1", "Companies/1"))
                .hasMessageContaining("item with the same ID was already added");
    }
}
