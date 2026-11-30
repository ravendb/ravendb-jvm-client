package net.ravendb.client.test.mailingList;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.queries.Query;
import net.ravendb.client.documents.session.IDocumentSession;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class SpuriousSaveChangesTest extends RemoteTestBase {

    @Test
    public void willNotSaveUnmodifiedDocuments() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                session.store(new Item("f"), "items/1");
                session.saveChanges();
            }

            try (IDocumentSession session = store.openSession()) {
                List<Item> result = session.query(Item.class, Query.collection("items"))
                        .toList();
                assertThat(result)
                        .hasSize(1);
                assertThat(session.advanced().hasChanged(result.get(0)))
                        .isFalse();

                int old = session.advanced().getNumberOfRequests();
                session.saveChanges();
                assertThat(session.advanced().getNumberOfRequests())
                        .isEqualTo(old);
            }
        }
    }

    public static class Item {
        private String v;

        public Item() {
        }

        public Item(String v) {
            this.v = v;
        }

        public String getV() {
            return v;
        }

        public void setV(String v) {
            this.v = v;
        }
    }
}
