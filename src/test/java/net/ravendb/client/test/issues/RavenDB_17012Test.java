package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.documents.bulkInsert.BulkInsertOptions;
import net.ravendb.client.documents.operations.DatabaseStatistics;
import net.ravendb.client.documents.operations.GetStatisticsOperation;
import net.ravendb.client.documents.operations.attachments.CloseableAttachmentResult;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.documents.session.timeSeries.TimeSeriesEntry;
import net.ravendb.client.infrastructure.entities.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_17012Test extends RemoteTestBase {

    @ParameterizedTest
    @ValueSource(ints = { 10, 500, 5_000 })
    public void can_SkipOverwriteIfUnchanged(int docsCount) throws Exception {
        try (DocumentStore store = getDocumentStore()) {
            List<User> docs = new ArrayList<>();

            try (BulkInsertOperation bulk = store.bulkInsert()) {

                for (int i = 0; i < docsCount; i++) {
                    User user = new User();
                    user.setAge(i);
                    docs.add(user);
                    bulk.store(user, String.valueOf(i));
                }
            }

            DatabaseStatistics stats = store.maintenance().send(new GetStatisticsOperation());
            Long lastEtag = stats.getLastDocEtag();


            BulkInsertOptions options = new BulkInsertOptions();
            options.setSkipOverwriteIfUnchanged(true);
            try (BulkInsertOperation bulk = store.bulkInsert(options)) {
                for (int i = 0; i < docsCount; i++) {
                    User doc = docs.get(i);
                    bulk.store(doc, String.valueOf(i));
                }
            }

            stats = store.maintenance().send(new GetStatisticsOperation());
            assertThat(stats.getLastDocEtag())
                    .isEqualTo(lastEtag);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = { 10, 500, 5_000 })
    public void can_SkipOverwriteIfUnchanged_SomeDocuments(int docsCount) throws Exception {
        try (DocumentStore store = getDocumentStore()) {
            List<User> docs = new ArrayList<>();

            try (BulkInsertOperation bulk = store.bulkInsert()) {

                for (int i = 0; i < docsCount; i++) {
                    User user = new User();
                    user.setAge(i);
                    docs.add(user);
                    bulk.store(user, String.valueOf(i));
                }
            }

            DatabaseStatistics stats = store.maintenance().send(new GetStatisticsOperation());
            Long lastEtag = stats.getLastDocEtag();


            BulkInsertOptions options = new BulkInsertOptions();
            options.setSkipOverwriteIfUnchanged(true);
            try (BulkInsertOperation bulk = store.bulkInsert(options)) {
                for (int i = 0; i < docsCount; i++) {
                    User doc = docs.get(i);
                    if (i % 2 == 0) {
                        doc.setAge(2 * (i + 1));
                    }
                    bulk.store(doc, String.valueOf(i));
                }
            }

            stats = store.maintenance().send(new GetStatisticsOperation());
            assertThat(stats.getLastDocEtag())
                    .isEqualTo(lastEtag + docsCount / 2);
        }
    }

    @Test
    public void can_SkipOverwriteIfUnchanged_With_Attachment() throws Exception {
        try (DocumentStore store = getDocumentStore()) {
            String docId = UUID.randomUUID().toString();
            String attachmentName = UUID.randomUUID().toString();

            storeUser(store, docId, null);

            try (IDocumentSession session = store.openSession()) {
                session.advanced().attachments().store(docId, attachmentName, new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8)));
                session.saveChanges();
            }

            Long lastEtag = store.maintenance().send(new GetStatisticsOperation()).getLastDocEtag();

            storeUser(store, docId, true);

            assertThat(store.maintenance().send(new GetStatisticsOperation()).getLastDocEtag())
                    .isEqualTo(lastEtag);

            try (IDocumentSession session = store.openSession()) {
                try (CloseableAttachmentResult attachment = session.advanced().attachments().get(docId, attachmentName)) {
                    assertThat(attachment)
                            .isNotNull();
                }
            }
        }
    }

    @Test
    public void can_SkipOverwriteIfUnchanged_With_Counter() throws Exception {
        try (DocumentStore store = getDocumentStore()) {
            String docId = UUID.randomUUID().toString();
            String counterName = UUID.randomUUID().toString();

            storeUser(store, docId, null);

            try (IDocumentSession session = store.openSession()) {
                session.countersFor(docId).increment(counterName, 1);
                session.saveChanges();
            }

            Long lastEtag = store.maintenance().send(new GetStatisticsOperation()).getLastDocEtag();

            storeUser(store, docId, true);

            assertThat(store.maintenance().send(new GetStatisticsOperation()).getLastDocEtag())
                    .isEqualTo(lastEtag);

            try (IDocumentSession session = store.openSession()) {
                assertThat(session.countersFor(docId).get(counterName))
                        .isEqualTo(1);
            }
        }
    }

    @Test
    public void can_SkipOverwriteIfUnchanged_With_TimeSeries() throws Exception {
        try (DocumentStore store = getDocumentStore()) {
            String docId = UUID.randomUUID().toString();
            String timeSeriesName = UUID.randomUUID().toString();

            storeUser(store, docId, null);

            try (IDocumentSession session = store.openSession()) {
                session.timeSeriesFor(docId, timeSeriesName).append(new Date(), 1);
                session.saveChanges();
            }

            Long lastEtag = store.maintenance().send(new GetStatisticsOperation()).getLastDocEtag();

            storeUser(store, docId, true);

            assertThat(store.maintenance().send(new GetStatisticsOperation()).getLastDocEtag())
                    .isEqualTo(lastEtag);

            try (IDocumentSession session = store.openSession()) {
                TimeSeriesEntry[] entries = session.timeSeriesFor(docId, timeSeriesName).get();
                assertThat(entries)
                        .hasSize(1);
            }
        }
    }

    private static void storeUser(DocumentStore store, String docId, Boolean skipOverwriteIfUnchanged) {
        BulkInsertOptions options = null;
        if (skipOverwriteIfUnchanged != null) {
            options = new BulkInsertOptions();
            options.setSkipOverwriteIfUnchanged(skipOverwriteIfUnchanged);
        }

        try (BulkInsertOperation bulk = store.bulkInsert(options)) {
            User user = new User();
            user.setName(docId);
            bulk.store(user, docId);
        }
    }
}
