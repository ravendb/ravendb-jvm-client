package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.Lazy;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.infrastructure.entities.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_20831Test extends RemoteTestBase {

    @Test
    public void can_Use_LongCountLazily() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession s = store.openSession()) {
                User user = new User();
                user.setName("John");
                s.store(user);
                s.saveChanges();
            }

            try (IDocumentSession s = store.openSession()) {
                Lazy<Integer> count = s.query(User.class)
                        .whereNotEquals("name", null)
                        .countLazily();

                assertThat(count.getValue())
                        .isEqualTo(1);

                Lazy<Long> longCount = s.query(User.class)
                        .whereNotEquals("name", null)
                        .longCountLazily();

                assertThat(longCount.getValue())
                        .isEqualTo(1L);
            }

            try (IDocumentSession s = store.openSession()) {
                Lazy<Integer> count = s.advanced().documentQuery(User.class)
                        .whereNotEquals("name", null)
                        .countLazily();

                assertThat(count.getValue())
                        .isEqualTo(1);

                Lazy<Long> longCount = s.advanced().documentQuery(User.class)
                        .whereNotEquals("name", null)
                        .longCountLazily();

                assertThat(longCount.getValue())
                        .isEqualTo(1L);
            }
        }
    }
}
