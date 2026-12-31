package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.session.IDocumentSession;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_3276Test extends RemoteTestBase {

    @Test
    public void dictionary_with_empty_string_as_key_should_fail_storing_in_db() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                session.store(createEntity());
                session.saveChanges();
            }

            assertEntity(store);
        }
    }

    @Test
    public void dictionary_with_empty_string_as_key_should_fail_bulk_insert() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                bulkInsert.store(createEntity());
            }

            assertEntity(store);
        }
    }

    private static TestEntity createEntity() {
        TestEntity entity = new TestEntity();
        entity.setItems(Collections.singletonMap("", "value for empty string"));
        return entity;
    }

    private static void assertEntity(IDocumentStore store) {
        try (IDocumentSession session = store.openSession()) {
            TestEntity entity = session.load(TestEntity.class, "TestEntities/1-A");
            assertThat(entity)
                    .isNotNull();
            assertThat(entity.getItems())
                    .hasSize(1)
                    .containsEntry("", "value for empty string");
        }
    }

    public static class TestEntity {
        private String id;
        private Map<String, String> items;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public Map<String, String> getItems() {
            return items;
        }

        public void setItems(Map<String, String> items) {
            this.items = items;
        }
    }
}
