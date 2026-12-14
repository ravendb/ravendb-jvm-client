package net.ravendb.client.test.server.etl.raven;

import net.ravendb.client.ReplicationTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.operations.connectionStrings.PutConnectionStringOperation;
import net.ravendb.client.documents.operations.etl.AddEtlOperation;
import net.ravendb.client.documents.operations.etl.RavenConnectionString;
import net.ravendb.client.documents.operations.etl.RavenEtlConfiguration;
import net.ravendb.client.documents.operations.etl.Transformation;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.infrastructure.DisabledOnPullRequest;
import net.ravendb.client.infrastructure.EnableOnServer;
import net.ravendb.client.infrastructure.entities.User;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

@DisabledOnPullRequest
public class RavenEtlSkipOverwriteIfUnchangedTest extends ReplicationTestBase {

    private int markerCount;

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    @EnableOnServer(thresholdVersion = "7.2.11")
    public void shouldNotRewriteDestinationDocumentWhenTransformedResultIsUnchanged(boolean skipOverwriteIfUnchanged) throws Exception {
        try (IDocumentStore src = getDocumentStore();
             IDocumentStore dest = getDocumentStore()) {
            addEtl(src, dest, skipOverwriteIfUnchanged, "loadToUsers({ name: this.name });");

            try (IDocumentSession session = src.openSession()) {
                User user = new User();
                user.setName("Joe");
                user.setAge(30);
                session.store(user, "users/1");
                session.saveChanges();
            }

            waitForEtlToComplete(src, dest);
            String initial = getChangeVector(dest);

            // Age isn't loaded by the script, so the transformed result is identical
            updateUser(src, user -> user.setAge(31));
            waitForEtlToComplete(src, dest);
            String afterUnloadedChange = getChangeVector(dest);

            if (skipOverwriteIfUnchanged) {
                assertThat(afterUnloadedChange)
                        .isEqualTo(initial);
            } else {
                assertThat(afterUnloadedChange)
                        .isNotEqualTo(initial);
            }

            // Name is loaded by the script, so the destination must be updated in both modes
            updateUser(src, user -> user.setName("Doe"));
            waitForEtlToComplete(src, dest);

            assertThat(getChangeVector(dest))
                    .isNotEqualTo(afterUnloadedChange);

            try (IDocumentSession session = dest.openSession()) {
                User user = session.load(User.class, "users/1");
                assertThat(user.getName())
                        .isEqualTo("Doe");
            }
        }
    }

    private void addEtl(IDocumentStore src, IDocumentStore dest, boolean skipOverwriteIfUnchanged, String script) {
        String connectionStringName = src.getDatabase() + " to " + dest.getDatabase();

        RavenConnectionString connectionString = new RavenConnectionString();
        connectionString.setName(connectionStringName);
        connectionString.setDatabase(dest.getDatabase());
        connectionString.setTopologyDiscoveryUrls(dest.getUrls());
        src.maintenance().send(new PutConnectionStringOperation<>(connectionString));

        Transformation transformation = new Transformation();
        transformation.setName("Users");
        transformation.setCollections(Collections.singletonList("Users"));
        transformation.setScript(script);

        RavenEtlConfiguration configuration = new RavenEtlConfiguration();
        configuration.setName(connectionStringName);
        configuration.setConnectionStringName(connectionStringName);
        configuration.setSkipOverwriteIfUnchanged(skipOverwriteIfUnchanged);
        configuration.setTransforms(Collections.singletonList(transformation));

        src.maintenance().send(new AddEtlOperation<>(configuration));
    }

    // The C# test waits on the server's ETL notifications, which the client can't observe.
    // ETL sends a collection's documents in etag order, so once a marker stored after the
    // change reaches the destination, the change was processed too.
    private void waitForEtlToComplete(IDocumentStore src, IDocumentStore dest) {
        String markerId = "users/marker-" + (++markerCount);

        try (IDocumentSession session = src.openSession()) {
            User marker = new User();
            marker.setName("marker");
            session.store(marker, markerId);
            session.saveChanges();
        }

        assertThat(waitForDocumentToReplicate(dest, User.class, markerId, 60_000))
                .isNotNull();
    }

    private static void updateUser(IDocumentStore store, Consumer<User> update) {
        try (IDocumentSession session = store.openSession()) {
            User user = session.load(User.class, "users/1");
            update.accept(user);
            session.saveChanges();
        }
    }

    private static String getChangeVector(IDocumentStore store) {
        try (IDocumentSession session = store.openSession()) {
            User user = session.load(User.class, "users/1");
            return session.advanced().getChangeVectorFor(user);
        }
    }
}
