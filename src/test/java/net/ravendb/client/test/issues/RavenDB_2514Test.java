package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.exceptions.documents.bulkinsert.BulkInsertAbortedException;
import net.ravendb.client.infrastructure.entities.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class RavenDB_2514Test extends RemoteTestBase {

    @Test
    public void canKillBulkInsert() throws Exception {
        int bulkInsertSize = 2000;

        try (IDocumentStore store = getDocumentStore()) {
            BulkInsertOperation bulkInsert = store.bulkInsert();

            for (int i = 0; i < bulkInsertSize; i++) {
                User user = new User();
                user.setName("New Data");
                bulkInsert.store(user);
            }

            bulkInsert.abort();

            assertThatThrownBy(() -> {
                for (int i = 0; i < bulkInsertSize; i++) {
                    User user = new User();
                    user.setName("New Data" + i);
                    bulkInsert.store(user);
                    Thread.sleep(30);
                }
            }).isInstanceOf(BulkInsertAbortedException.class);

            assertThatThrownBy(bulkInsert::close)
                    .isInstanceOf(BulkInsertAbortedException.class);
        }
    }
}
