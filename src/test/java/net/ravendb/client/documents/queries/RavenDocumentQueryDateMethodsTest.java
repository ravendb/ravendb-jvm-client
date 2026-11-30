package net.ravendb.client.documents.queries;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.session.IDocumentQuery;
import net.ravendb.client.documents.session.IDocumentSession;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// Node port: test/Documents/Queries/RavenQueryDateMethodsTest.ts
// (now(offset) and today() RQL shape are already covered by test.client.queries.NowTodayQueryTest)
public class RavenDocumentQueryDateMethodsTest extends RemoteTestBase {

    public static class Order {
        private String id;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }
    }

    private static IDocumentQuery<Order> orders(IDocumentSession session) {
        return session.query(Order.class, Query.collection("orders"));
    }

    @Test
    public void whereGreaterThanWithNowGeneratesServerSideNow() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IndexQuery indexQuery = orders(session)
                    .whereGreaterThan("createdAt", RavenDocumentQuery.now())
                    .getIndexQuery();

            assertThat(indexQuery.getQuery()).contains("createdAt > now()");
        }
    }

    @Test
    public void whereEqualsWithNowGeneratesNow() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IndexQuery indexQuery = orders(session)
                    .whereEquals("snapshotAt", RavenDocumentQuery.now())
                    .getIndexQuery();

            assertThat(indexQuery.getQuery()).contains("snapshotAt = now()");
        }
    }

    @Test
    public void nowWithoutOffsetPassesNoQueryParameter() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IndexQuery indexQuery = orders(session)
                    .whereGreaterThan("createdAt", RavenDocumentQuery.now())
                    .getIndexQuery();

            assertThat(indexQuery.getQueryParameters()).isEmpty();
        }
    }

    @Test
    public void todayPassesNoQueryParameter() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IndexQuery indexQuery = orders(session)
                    .whereGreaterThanOrEqual("date", RavenDocumentQuery.today())
                    .getIndexQuery();

            assertThat(indexQuery.getQueryParameters()).isEmpty();
        }
    }
}
