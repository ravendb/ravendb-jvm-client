package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.operations.DatabaseStatistics;
import net.ravendb.client.documents.operations.GetStatisticsOperation;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.infrastructure.entities.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_11902Test extends RemoteTestBase {

    @Test
    public void can_insert_doc_with_single_quotation_char_in_id() throws Exception {
        String[] ids = {
                "GeoData/D'horn/113736",
                "GeoData/D\"horn/113736",
                "GeoData/D\\\"horn/113736"
        };

        try (IDocumentStore store = getDocumentStore()) {
            for (String id : ids) {
                try (IDocumentSession session = store.openSession()) {
                    User user = new User();
                    user.setId(id);
                    session.store(user);
                    session.saveChanges();
                }
            }

            for (String id : ids) {
                try (BulkInsertOperation bulk = store.bulkInsert()) {
                    User user = new User();
                    user.setId(id);
                    bulk.store(user);
                }
            }

            DatabaseStatistics stats = store.maintenance().send(new GetStatisticsOperation());
            assertThat(stats.getCountOfDocuments())
                    .isEqualTo(2 + 1); // + hilo
        }
    }
}
