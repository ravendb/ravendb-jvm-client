package net.ravendb.client.documents.queries;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.session.IDocumentQuery;
import net.ravendb.client.documents.session.IDocumentSession;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Node port: test/Documents/Queries/WithTagTest.ts
// (setting the tag is already covered by test.client.queries.QueryTagTest#tagIsSetOnIndexQuery)
public class WithTagTest extends RemoteTestBase {

    public static class Order {
        private String id;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }
    }

    @Test
    public void withNoTagTagIsNull() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IndexQuery indexQuery = session.query(Order.class, Query.collection("orders")).getIndexQuery();

            assertThat(indexQuery.getTag()).isNull();
        }
    }

    @Test
    public void withTagIsChainable() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IDocumentQuery<Order> query = session.query(Order.class, Query.collection("orders"));
            IDocumentQuery<Order> returned = query.withTag("x");

            assertThat(returned).isSameAs(query);
            assertThat(returned.getIndexQuery().getTag()).isEqualTo("x");
        }
    }

    @Test
    public void withTagEmptyOrWhitespaceThrows() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IDocumentQuery<Order> query = session.query(Order.class, Query.collection("orders"));

            assertThatThrownBy(() -> query.withTag(""))
                    .hasMessageContaining("Query tag cannot be null or whitespace");
            assertThatThrownBy(() -> query.withTag("   "))
                    .hasMessageContaining("Query tag cannot be null or whitespace");
        }
    }
}
