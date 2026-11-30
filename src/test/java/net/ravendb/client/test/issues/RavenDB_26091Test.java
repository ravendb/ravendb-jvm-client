package net.ravendb.client.test.issues;

import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.documents.session.IDocumentQuery;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.documents.session.NullsOrdering;
import net.ravendb.client.documents.session.OrderingType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * RQL rendering of NullsOrdering. Pure query building, no server is contacted.
 * Cases already pinned by NullsOrderingQueryTest are not repeated here.
 */
public class RavenDB_26091Test {

    private DocumentStore store;

    @BeforeEach
    public void setUp() {
        store = new DocumentStore("http://127.0.0.1:1", "db");
        store.initialize();
    }

    @AfterEach
    public void tearDown() {
        store.close();
    }

    private String rql(Function<IDocumentQuery<Item>, IDocumentQuery<Item>> build) {
        try (IDocumentSession session = store.openSession()) {
            IDocumentQuery<Item> query = session.advanced().documentQuery(Item.class, null, "items", false);
            return build.apply(query).toString();
        }
    }

    @Test
    public void orderByWithNullsOrderingLastEmitsNullsLast() {
        String rql = rql(q -> q.orderBy("name", NullsOrdering.LAST, OrderingType.STRING));

        assertThat(rql).contains("nulls last").doesNotContain("desc");
    }

    @Test
    public void orderByDescendingWithNullsOrderingFirstEmitsDescNullsFirst() {
        String rql = rql(q -> q.orderByDescending("name", NullsOrdering.FIRST, OrderingType.STRING));

        assertThat(rql).contains("desc").contains("nulls first");
    }

    @Test
    public void standardOrderByWithoutNullsOrderingDoesNotEmitNullsClause() {
        String rql = rql(q -> q.orderBy("name"));

        assertThat(rql).doesNotContain("nulls");
    }

    @Test
    public void orderByWithOrderingTypeLongAndNullsOrderingFirstEmitsBoth() {
        String rql = rql(q -> q.orderBy("age", NullsOrdering.FIRST, OrderingType.LONG));

        assertThat(rql).contains("as long").contains("nulls first");
    }

    @Test
    public void orderByDescendingWithoutNullsOrderingDoesNotEmitNullsClause() {
        String rql = rql(q -> q.orderByDescending("name"));

        assertThat(rql).doesNotContain("nulls").contains("desc");
    }

    @Test
    public void orderByDistanceLatLngWithNullsOrderingLastEmitsNullsLast() {
        String rql = rql(q -> q.orderByDistance("location", 48.85, 2.35, NullsOrdering.LAST));

        assertThat(rql).contains("spatial.distance(").contains("nulls last").doesNotContain("desc");
    }

    @Test
    public void orderByDistanceLatLngWithoutNullsOrderingDoesNotEmitNullsClause() {
        String rql = rql(q -> q.orderByDistance("location", 48.85, 2.35));

        assertThat(rql).contains("spatial.distance(").doesNotContain("nulls");
    }

    @Test
    public void orderByDistanceWktWithNullsOrderingFirstEmitsNullsFirst() {
        String rql = rql(q -> q.orderByDistance("location", "POINT(2.35 48.85)", NullsOrdering.FIRST));

        assertThat(rql).contains("spatial.distance(").contains("nulls first");
    }

    @Test
    public void orderByDistanceDescendingLatLngWithNullsOrderingFirstEmitsDescNullsFirst() {
        String rql = rql(q -> q.orderByDistanceDescending("location", 48.85, 2.35, NullsOrdering.FIRST));

        assertThat(rql).contains("spatial.distance(").contains("desc").contains("nulls first");
    }

    @Test
    public void orderByDistanceDescendingLatLngWithNullsOrderingLastEmitsDescNullsLast() {
        String rql = rql(q -> q.orderByDistanceDescending("location", 48.85, 2.35, NullsOrdering.LAST));

        assertThat(rql).contains("spatial.distance(").contains("desc").contains("nulls last");
    }

    @Test
    public void orderByDistanceDescendingLatLngWithoutNullsOrderingDoesNotEmitNullsClause() {
        String rql = rql(q -> q.orderByDistanceDescending("location", 48.85, 2.35));

        assertThat(rql).contains("spatial.distance(").contains("desc").doesNotContain("nulls");
    }

    @Test
    public void orderByDistanceDescendingWktWithNullsOrderingLastEmitsDescNullsLast() {
        String rql = rql(q -> q.orderByDistanceDescending("location", "POINT(2.35 48.85)", NullsOrdering.LAST));

        assertThat(rql).contains("spatial.distance(").contains("desc").contains("nulls last");
    }

    @Test
    public void orderByDistanceLatLngWithRoundFactorAndNullsOrderingFirstEmitsNullsFirst() {
        String rql = rql(q -> q.orderByDistance("location", 48.85, 2.35, 0.001, NullsOrdering.FIRST));

        assertThat(rql).contains("spatial.distance(").contains("nulls first");
    }

    @Test
    public void orderByDistanceDescendingLatLngWithRoundFactorAndNullsOrderingFirstEmitsDescNullsFirst() {
        String rql = rql(q -> q.orderByDistanceDescending("location", 48.85, 2.35, 0.001, NullsOrdering.FIRST));

        assertThat(rql).contains("spatial.distance(").contains("desc").contains("nulls first");
    }

    @Test
    public void orderByDistanceDescendingWktWithRoundFactorAndNullsOrderingLastEmitsDescNullsLast() {
        String rql = rql(q -> q.orderByDistanceDescending("location", "POINT(2.35 48.85)", 0.001, NullsOrdering.LAST));

        assertThat(rql).contains("spatial.distance(").contains("desc").contains("nulls last");
    }

    public static class Item {
        private String name;
        private Long age;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Long getAge() {
            return age;
        }

        public void setAge(Long age) {
            this.age = age;
        }
    }
}
