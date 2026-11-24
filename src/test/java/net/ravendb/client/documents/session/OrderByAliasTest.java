package net.ravendb.client.documents.session;

import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.documents.queries.Query;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// Node port: test/Documents/Queries/OrderByAliasTest.ts
// Offline: builds the RQL only, nothing is sent to a server.
public class OrderByAliasTest {

    public static class Order {
        private String id;
        private String company;
        private double freight;
        private String name;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getCompany() {
            return company;
        }

        public void setCompany(String company) {
            this.company = company;
        }

        public double getFreight() {
            return freight;
        }

        public void setFreight(double freight) {
            this.freight = freight;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }

    private DocumentStore store;
    private IDocumentSession session;

    @BeforeEach
    public void setUp() {
        store = new DocumentStore("http://localhost:8080", "db");
        store.initialize();
        session = store.openSession();
    }

    @AfterEach
    public void tearDown() {
        session.close();
        store.close();
    }

    private IDocumentQuery<Order> query() {
        return session.query(Order.class, Query.collection("Orders"));
    }

    @Test
    public void prefixesOrderByFieldsWithAliasKeepingOrderingAndDirection() {
        IDocumentQuery<Order> q = query()
                .whereEquals("company", "companies/1")
                .orderBy("freight", OrderingType.DOUBLE)
                .orderByDescending("name");

        ((AbstractDocumentQuery<?, ?>) q).addFromAliasToWhereTokens("o");
        ((AbstractDocumentQuery<?, ?>) q).addFromAliasToOrderByTokens("o");

        assertThat(q.toString())
                .isEqualTo("from 'Orders' where o.company = $p0 order by o.freight as double, o.name desc");
    }

    @Test
    public void keepsOrderingTypeAndNullsOrderingAfterAliasing() {
        IDocumentQuery<Order> q = query()
                .orderBy("name", NullsOrdering.FIRST, OrderingType.ALPHA_NUMERIC);

        ((AbstractDocumentQuery<?, ?>) q).addFromAliasToOrderByTokens("o");

        assertThat(q.toString()).isEqualTo("from 'Orders' order by o.name as alphaNumeric nulls first");
    }

    @Test
    public void leavesIdAndRqlMethodsUntouched() {
        IDocumentQuery<Order> q = query()
                .orderBy("id()")
                .orderByScore()
                .randomOrdering();

        ((AbstractDocumentQuery<?, ?>) q).addFromAliasToOrderByTokens("o");

        assertThat(q.toString()).isEqualTo("from 'Orders' order by id(), score(), random()");
    }
}
