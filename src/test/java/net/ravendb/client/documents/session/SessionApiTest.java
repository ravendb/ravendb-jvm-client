package net.ravendb.client.documents.session;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.queries.Query;
import net.ravendb.client.infrastructure.entities.User;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// Node port: test/Documents/SessionApiTests.ts
public class SessionApiTest extends RemoteTestBase {

    @Test
    public void storeWithIdAndChangeVector() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                User user = new User();
                user.setName("John");

                session.store(user, "aaa", "users/1");

                assertThat(user.getId()).isEqualTo("users/1");
            }
        }
    }

    @Test
    public void storeWithOnlyId() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                User user = new User();
                user.setName("John");

                session.store(user, "users/1");

                assertThat(user.getId()).isEqualTo("users/1");
            }
        }
    }

    @Test
    public void loadByIdAndType() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            User user = new User();
            user.setName("John");

            try (IDocumentSession session = store.openSession()) {
                session.store(user);
                session.saveChanges();
            }

            try (IDocumentSession session = store.openSession()) {
                User result = session.load(User.class, user.getId());

                assertThat(result).isNotNull();
                assertThat(result.getName()).isEqualTo(user.getName());
            }
        }
    }

    @Test
    public void crudAndQueryUsingClasses() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            User user = new User();
            user.setName("John");

            try (IDocumentSession session = store.openSession()) {
                session.store(user);
                session.saveChanges();

                assertThat(user.getId()).isEqualTo("users/1-A");
            }

            try (IDocumentSession session = store.openSession()) {
                User loaded = session.load(User.class, user.getId());

                assertThat(loaded).isNotNull();
                assertThat(loaded.getName()).isEqualTo("John");
                assertThat(loaded.getClass()).isEqualTo(User.class);
            }

            try (IDocumentSession session = store.openSession()) {
                List<User> results = session.query(User.class, Query.collection("users")).toList();

                assertThat(results).hasSize(1);
                assertThat(results.get(0).getName()).isEqualTo("John");

                User loaded = session.load(User.class, user.getId());
                session.delete(loaded);
                session.saveChanges();
            }

            try (IDocumentSession session = store.openSession()) {
                assertThat(session.load(User.class, user.getId())).isNull();
            }
        }
    }
}
