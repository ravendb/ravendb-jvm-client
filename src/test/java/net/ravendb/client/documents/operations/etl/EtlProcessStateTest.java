package net.ravendb.client.documents.operations.etl;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

public class EtlProcessStateTest {

    @Test
    public void generateItemNameIsLocaleInvariant() {
        // mirrors C# ToLowerInvariant - under a Turkish locale "I".toLowerCase() is a dotless "ı"
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));

            assertThat(EtlProcessState.generateItemName("db", "MyETL", "TI"))
                    .isEqualTo("values/db/etl/myetl/ti");
        } finally {
            Locale.setDefault(original);
        }
    }
}
