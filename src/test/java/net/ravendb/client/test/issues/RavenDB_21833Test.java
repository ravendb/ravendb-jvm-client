package net.ravendb.client.test.issues;

import net.ravendb.client.documents.BulkInsertOperation;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_21833Test {

    @ParameterizedTest
    @CsvSource(value = {
            "5.4.109, false",
            "5.4.110, true",
            "6.0.1, false",
            "6.0.2, true",
            "6.1.0, true",
            "6.2.0, true",
            "7.0.0, true",
            "7.2.6, true",
            "NULL, false",
            "invalid, false"
    }, nullValues = "NULL")
    public void heartbeatShouldBeSentToSupportedServerVersions(String serverVersion, boolean expected) throws Exception {
        Method checkServerVersion = BulkInsertOperation.class.getDeclaredMethod("checkServerVersion", String.class);
        checkServerVersion.setAccessible(true);

        assertThat(checkServerVersion.invoke(null, serverVersion))
                .isEqualTo(expected);
    }
}
