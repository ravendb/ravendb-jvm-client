package net.ravendb.client.documents.session;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.queries.IndexQuery;
import net.ravendb.client.documents.queries.Query;
import net.ravendb.client.infrastructure.entities.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// Node port: test/Documents/Session/AbstractDocumentQueryTest.ts (range queries with falsy values)
public class AbstractDocumentQueryRangeTest extends RemoteTestBase {

    private static IDocumentQuery<User> users(IDocumentSession session) {
        return session.query(User.class, Query.collection("users"));
    }

    @Test
    public void whereBetweenPreservesZeroAsBoundary() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IndexQuery indexQuery = users(session).whereBetween("age", 0, 100).getIndexQuery();

            assertThat(indexQuery.getQueryParameters().get("p0")).isEqualTo(0);
            assertThat(indexQuery.getQueryParameters().get("p1")).isEqualTo(100);
        }
    }

    @Test
    public void whereGreaterThanPreservesZero() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IndexQuery indexQuery = users(session).whereGreaterThan("count", 0).getIndexQuery();

            assertThat(indexQuery.getQueryParameters().get("p0")).isEqualTo(0);
        }
    }

    @Test
    public void whereLessThanPreservesZero() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IndexQuery indexQuery = users(session).whereLessThan("count", 0).getIndexQuery();

            assertThat(indexQuery.getQueryParameters().get("p0")).isEqualTo(0);
        }
    }

    @Test
    public void whereGreaterThanOrEqualPreservesZero() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IndexQuery indexQuery = users(session).whereGreaterThanOrEqual("count", 0).getIndexQuery();

            assertThat(indexQuery.getQueryParameters().get("p0")).isEqualTo(0);
        }
    }

    @Test
    public void whereLessThanOrEqualPreservesZero() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IndexQuery indexQuery = users(session).whereLessThanOrEqual("count", 0).getIndexQuery();

            assertThat(indexQuery.getQueryParameters().get("p0")).isEqualTo(0);
        }
    }

    @Test
    public void whereBetweenWithNullStartUsesWildcard() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IndexQuery indexQuery = users(session).whereBetween("age", null, 100).getIndexQuery();

            assertThat(indexQuery.getQueryParameters().get("p0")).isEqualTo("*");
        }
    }

    @Test
    public void whereBetweenPreservesEmptyString() throws Exception {
        try (IDocumentStore store = getDocumentStore();
             IDocumentSession session = store.openSession()) {
            IndexQuery indexQuery = users(session).whereBetween("name", "", "Z").getIndexQuery();

            assertThat(indexQuery.getQueryParameters().get("p0")).isEqualTo("");
        }
    }
}
