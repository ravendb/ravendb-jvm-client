package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.operations.AI.AiConnectionString;
import net.ravendb.client.documents.operations.AI.AiModelType;
import net.ravendb.client.documents.operations.AI.EmbeddedSettings;
import net.ravendb.client.documents.operations.connectionStrings.PutConnectionStringOperation;
import net.ravendb.client.exceptions.BadRequestException;
import net.ravendb.client.infrastructure.EnableOnServer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnableOnServer(thresholdVersion = "7.2.8")
public class RavenDB_27682Test extends RemoteTestBase {

    @ParameterizedTest
    @ValueSource(ints = { 0, -1 })
    public void putConnectionString_RejectsNonPositiveEmbeddingsMaxConcurrentBatches(int embeddingsMaxConcurrentBatches) throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            EmbeddedSettings embeddedSettings = new EmbeddedSettings();
            embeddedSettings.setEmbeddingsMaxConcurrentBatches(embeddingsMaxConcurrentBatches);

            AiConnectionString connectionString = new AiConnectionString();
            connectionString.setName("invalid connection");
            // what the internal C# GenerateIdentifier() makes of the name
            connectionString.setIdentifier("invalid-connection");
            connectionString.setModelType(AiModelType.TextEmbeddings);
            connectionString.setEmbeddedSettings(embeddedSettings);

            assertThatThrownBy(() -> store.maintenance().send(new PutConnectionStringOperation<>(connectionString)))
                    .isExactlyInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Value of `EmbeddingsMaxConcurrentBatches` field must be a positive number.");
        }
    }
}
