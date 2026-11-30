package net.ravendb.client.documents.queries;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.documents.subscriptions.SubscriptionState;
import net.ravendb.client.infrastructure.entities.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// Node port: test/Documents/QueryOverloadsTest.ts
public class QueryOverloadsTest extends RemoteTestBase {

    private static final String WKT = "POINT(10 20)";

    @Test
    public void acceptsIsMapReduceInDocumentQuery() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                assertThat(session.advanced().documentQuery(User.class, "Users/ByName", null, true).toString())
                        .isEqualTo("from index 'Users/ByName'");
            }
        }
    }

    @Test
    public void selectsFieldsFromQueryData() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                String rql = session.query(User.class)
                        .selectFields(User.class, new QueryData(new String[]{"name"}, new String[]{"name"}))
                        .toString();

                assertThat(rql).startsWith("from 'Users' select name");
            }
        }
    }

    @Test
    public void ordersByDistanceToShapeWithRoundFactor() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                assertThat(session.query(User.class).orderByDistance("location", WKT, 2).toString())
                        .isEqualTo("from 'Users' order by spatial.distance(location, spatial.wkt($p1), $p0)");
                assertThat(session.query(User.class).orderByDistanceDescending("location", WKT, 2).toString())
                        .isEqualTo("from 'Users' order by spatial.distance(location, spatial.wkt($p1), $p0) desc");
            }
        }
    }

    @Test
    public void createsSubscriptionForDocumentTypeInGivenDatabase() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            String name = store.subscriptions().create(User.class, null, store.getDatabase());

            SubscriptionState state = store.subscriptions().getSubscriptionState(name, store.getDatabase());
            assertThat(state.getQuery()).isEqualTo("from 'Users' as doc");
        }
    }
}
