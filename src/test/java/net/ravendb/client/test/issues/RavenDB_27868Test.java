package net.ravendb.client.test.issues;

import net.ravendb.client.documents.operations.etl.queue.KafkaConnectionSettings;
import net.ravendb.client.extensions.JsonExtensions;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Port of the client-side test of C# SlowTests.Issues.RavenDB_27868; the other tests there cover server ETL processes.
 */
public class RavenDB_27868Test {

    // the Java client has no KafkaConnectionSettings.equals, so the ConnectionOptions read from JSON are compared instead
    @Test
    public void kafkaConnectionSettings_equality_ignores_option_key_case() throws Exception {
        KafkaConnectionSettings upper = readKafkaConnectionSettings("Client.Id");
        KafkaConnectionSettings lower = readKafkaConnectionSettings("client.id");

        assertThat(upper.getConnectionOptions()).isEqualTo(lower.getConnectionOptions());
        assertThat(lower.getConnectionOptions()).isEqualTo(upper.getConnectionOptions());
    }

    private static KafkaConnectionSettings readKafkaConnectionSettings(String optionKey) throws IOException {
        return JsonExtensions.getDefaultMapper().readValue(
                "{\"BootstrapServers\":\"localhost:1234\",\"ConnectionOptions\":{\"" + optionKey + "\":\"raven\"}}",
                KafkaConnectionSettings.class);
    }
}
