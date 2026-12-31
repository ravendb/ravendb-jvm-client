package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.serverwide.DatabaseRecord;
import net.ravendb.client.serverwide.operations.CreateDatabaseOperation;
import net.ravendb.client.serverwide.operations.DeleteDatabasesOperation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_18643Test extends RemoteTestBase {


    @Test
    @Timeout(value = 3, unit = TimeUnit.MINUTES)
    public void canGetProgressOfBulkInsert() throws Exception {
        List<String> lastInsertedDocId = new ArrayList<>();

        try (DocumentStore store = getDocumentStore()) {
            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {

                bulkInsert.addOnProgress((sender, event) -> {
                    lastInsertedDocId.add(event.getProgress().getLastProcessedId());
                    assertThat(event.getProgress().getLastProcessedId())
                            .isNotEmpty();
                });

                int i = 0;

                while (lastInsertedDocId.isEmpty()) {
                    ExampleItem exampleItem = new ExampleItem();
                    exampleItem.setName("ExampleItem/" + i++);
                    bulkInsert.store(exampleItem);
                    Thread.sleep(200);
                }

                assertThat(lastInsertedDocId)
                        .isNotEmpty();
            }
        }
    }

    @Test
    public void canGetProgressOfBulkInsertToNonDefaultDatabase() throws Exception {
        List<String> lastInsertedDocId = new CopyOnWriteArrayList<>();

        try (DocumentStore store = getDocumentStore()) {
            String dbName = store.getDatabase() + "_bulk";
            store.maintenance().server().send(new CreateDatabaseOperation(new DatabaseRecord(dbName)));

            try {
                // only the first document is flushed immediately, so subscribe before it is sent
                store.changes(dbName, "A").ensureConnectedNow();

                try (BulkInsertOperation bulkInsert = store.bulkInsert(dbName)) {

                    bulkInsert.addOnProgress((sender, event) -> lastInsertedDocId.add(event.getProgress().getLastProcessedId()));

                    int i = 0;
                    long deadline = System.currentTimeMillis() + 30_000;

                    while (lastInsertedDocId.isEmpty() && System.currentTimeMillis() < deadline) {
                        ExampleItem exampleItem = new ExampleItem();
                        exampleItem.setName("ExampleItem/" + i++);
                        bulkInsert.store(exampleItem);
                        Thread.sleep(200);
                    }

                    assertThat(lastInsertedDocId)
                            .isNotEmpty();
                }
            } finally {
                store.maintenance().server().send(new DeleteDatabasesOperation(dbName, true));
            }
        }
    }

    public static class ExampleItem {
        private String name;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }
}
