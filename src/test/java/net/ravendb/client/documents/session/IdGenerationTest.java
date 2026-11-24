package net.ravendb.client.documents.session;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.infrastructure.entities.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class IdGenerationTest extends RemoteTestBase {

    @Test
    public void givenEmptyStringForId_returnsGuid() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            User user = new User();
            user.setName("Greg");

            try (IDocumentSession session = store.openSession()) {
                session.store(user, "");
                session.saveChanges();
            }

            assertThat(user.getId())
                    .matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
        }
    }

    @Test
    public void givenIdEndingWithSlash_returnsNodeBasedId() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            User user = new User();
            user.setName("Greg");

            try (IDocumentSession session = store.openSession()) {
                session.store(user, "users/");
                session.saveChanges();
            }

            assertThat(user.getId()).isEqualTo("users/0000000000000000001-A");
        }
    }

    @Test
    public void givenIdEndingWithPipe_returnsClusterWideId() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            User user = new User();
            user.setName("Greg");

            try (IDocumentSession session = store.openSession()) {
                session.store(user, "users|");
                session.saveChanges();
            }

            assertThat(user.getId()).isEqualTo("users/1");
        }
    }
}
