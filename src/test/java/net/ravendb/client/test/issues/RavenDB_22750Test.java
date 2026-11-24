package net.ravendb.client.test.issues;

import com.google.common.collect.Sets;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.commands.StreamResult;
import net.ravendb.client.documents.indexes.AbstractJavaScriptIndexCreationTask;
import net.ravendb.client.documents.operations.indexes.StopIndexingOperation;
import net.ravendb.client.documents.session.IDocumentQuery;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.documents.session.QueryStatistics;
import net.ravendb.client.documents.session.StreamQueryStatistics;
import net.ravendb.client.infrastructure.orders.Company;
import net.ravendb.client.documents.CloseableIterator;
import net.ravendb.client.primitives.Reference;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// The server reports DateTime.MinValue as the index timestamp of an index that has not run a batch yet.
// The client has to hand that back as a valid Date, the same way it does for a real timestamp.
public class RavenDB_22750Test extends RemoteTestBase {

    public static class Companies_ByName extends AbstractJavaScriptIndexCreationTask {
        public Companies_ByName() {
            setMaps(Sets.newHashSet("map('Companies', function (c) { return { name: c.name }; })"));
        }
    }

    @Test
    public void indexTimestampAndLastQueryTimeAreValidDatesWhenTheIndexDidNotRunAnyBatchYet() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            // stopping indexing before the index is deployed guarantees it never runs a batch
            store.maintenance().send(new StopIndexingOperation());
            new Companies_ByName().execute(store);

            try (IDocumentSession session = store.openSession()) {
                Reference<QueryStatistics> stats = new Reference<>();
                session.query(Company.class, Companies_ByName.class)
                        .statistics(stats)
                        .toList();

                assertThat(stats.value.getIndexTimestamp()).isNotNull();
                assertThat(stats.value.getLastQueryTime()).isNotNull();
            }
        }
    }

    @Test
    public void indexTimestampAndLastQueryTimeAreValidDatesForACollectionQuery() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                Reference<QueryStatistics> stats = new Reference<>();
                session.query(Company.class)
                        .statistics(stats)
                        .toList();

                assertThat(stats.value.getIndexTimestamp()).isNotNull();
                assertThat(stats.value.getLastQueryTime()).isNotNull();
            }
        }
    }

    @Test
    public void streamingIndexTimestampIsAValidDateWhenTheIndexDidNotRunAnyBatchYet() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            store.maintenance().send(new StopIndexingOperation());
            new Companies_ByName().execute(store);

            try (IDocumentSession session = store.openSession()) {
                IDocumentQuery<Company> query = session.query(Company.class, Companies_ByName.class);

                Reference<StreamQueryStatistics> stats = new Reference<>();
                try (CloseableIterator<StreamResult<Company>> reader = session.advanced().stream(query, stats)) {
                    while (reader.hasNext()) {
                        reader.next();
                    }
                }

                assertThat(stats.value)
                        .as("stream statistics were not reported")
                        .isNotNull();
                // StreamQueryStatistics carries only indexTimestamp, no lastQueryTime
                assertThat(stats.value.getIndexTimestamp()).isNotNull();
            }
        }
    }
}
