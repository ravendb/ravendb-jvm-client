package net.ravendb.client.test.client.timeSeries;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.operations.timeSeries.GetTimeSeriesOperation;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.infrastructure.EnableOnServer;
import net.ravendb.client.infrastructure.entities.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@EnableOnServer(thresholdVersion = "7.2")
public class DeleteNonExistingTimeSeriesTest extends RemoteTestBase {

    @Test
    public void deleteRangeForNonExistingTimeSeriesShouldBeNoOp() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                session.store(new User(), "users/1-A");
                session.saveChanges();
            }

            try (IDocumentSession session = store.openSession()) {
                // delete the full range of a time series that does not exist - must be a no-op
                session.timeSeriesFor("users/1-A", "HR")
                        .delete();
                session.saveChanges();
            }

            assertThat(store.operations().send(new GetTimeSeriesOperation("users/1-A", "HR")))
                    .isNull();
            assertThat(store.operations().send(new GetTimeSeriesOperation("users/1-A", "HR", null, null)))
                    .isNull();
        }
    }
}
