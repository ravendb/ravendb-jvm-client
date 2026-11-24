package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.documents.session.OptimisticConcurrencyMode;
import net.ravendb.client.documents.session.SessionOptions;
import net.ravendb.client.documents.subscriptions.SubscriptionCreationOptions;
import net.ravendb.client.documents.subscriptions.SubscriptionWorker;
import net.ravendb.client.documents.subscriptions.SubscriptionWorkerOptions;
import net.ravendb.client.exceptions.ConcurrencyException;
import net.ravendb.client.infrastructure.EnableOnServer;
import net.ravendb.client.infrastructure.entities.User;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@EnableOnServer(thresholdVersion = "7.2")
public class RavenDB_25154_SubscriptionsTest extends RemoteTestBase {

    @Test
    public void subscription_WithTrackAllEntities_ShouldTrackMissingDocuments() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            SubscriptionCreationOptions creationOptions = new SubscriptionCreationOptions();
            creationOptions.setQuery("from Users");
            String subscriptionName = store.subscriptions().create(creationOptions);

            try (IDocumentSession session = store.openSession()) {
                User user = new User();
                user.setName("Jerry");
                user.setAge(30);
                session.store(user, "users/1-A");
                session.saveChanges();
            }

            SubscriptionWorkerOptions workerOptions = new SubscriptionWorkerOptions(subscriptionName);
            workerOptions.setMaxDocsPerBatch(10);

            CompletableFuture<Throwable> saveChangesError = new CompletableFuture<>();

            try (SubscriptionWorker<User> worker = store.subscriptions().getSubscriptionWorker(User.class, workerOptions)) {
                CompletableFuture<Void> run = worker.run(batch -> {
                    SessionOptions sessionOptions = new SessionOptions();
                    sessionOptions.setOptimisticConcurrencyMode(OptimisticConcurrencyMode.WRITES_AND_READS);

                    try (IDocumentSession session = batch.openSession(sessionOptions)) {
                        assertThat(session.load(User.class, "users/missing-A")).isNull();

                        try (IDocumentSession backgroundSession = store.openSession()) {
                            User missing = new User();
                            missing.setName("Missing User");
                            missing.setAge(40);
                            backgroundSession.store(missing, "users/missing-A");
                            backgroundSession.saveChanges();
                        }

                        session.saveChanges();
                        saveChangesError.completeExceptionally(new AssertionError("saveChanges should have thrown"));
                    } catch (Throwable e) {
                        saveChangesError.complete(e);
                    }
                });
                run.whenComplete((v, e) -> {
                    if (e != null) {
                        saveChangesError.completeExceptionally(e);
                    }
                });

                Throwable error = saveChangesError.get(60, TimeUnit.SECONDS);

                assertThat(error)
                        .isInstanceOf(ConcurrencyException.class)
                        .hasMessageContaining("Document 'users/missing-A' has been modified");
            }
        }
    }
}
