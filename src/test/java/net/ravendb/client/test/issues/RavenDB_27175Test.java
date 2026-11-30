package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.subscriptions.SubscriptionUpdateOptions;
import net.ravendb.client.documents.subscriptions.SubscriptionWorker;
import net.ravendb.client.documents.subscriptions.SubscriptionWorkerOptions;
import net.ravendb.client.infrastructure.orders.Company;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_27175Test extends RemoteTestBase {

    // The remaining Node cases of RavenDB_27175 exercise SubscriptionWorker.status / "stateChanged",
    // which the Java client does not have (API gap), so only the reconnection case is ported.

    @Test
    public void canBeNotifiedOnReconnectionOfAnIdleSubscription() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            String name = store.subscriptions().create(Company.class);

            SubscriptionWorkerOptions options = new SubscriptionWorkerOptions(name);
            options.setTimeToWaitBeforeConnectionRetry(Duration.ofMillis(16));

            try (SubscriptionWorker<Company> worker = store.subscriptions().getSubscriptionWorker(Company.class, options)) {
                AtomicInteger connections = new AtomicInteger();
                CountDownLatch firstConnection = new CountDownLatch(1);
                CountDownLatch reconnection = new CountDownLatch(1);
                CountDownLatch retry = new CountDownLatch(1);

                worker.addOnSubscriptionConnectionRetry(e -> retry.countDown());
                worker.addOnEstablishedSubscriptionConnection(v -> {
                    if (connections.incrementAndGet() == 1) {
                        firstConnection.countDown();
                    } else {
                        reconnection.countDown();
                    }
                });

                worker.run(batch -> { });

                assertThat(firstConnection.await(30, TimeUnit.SECONDS)).isTrue();

                // modifying the subscription query drops the connection, the worker is allowed to reconnect
                SubscriptionUpdateOptions update = new SubscriptionUpdateOptions();
                update.setName(name);
                update.setQuery("from Companies");
                store.subscriptions().update(update);

                assertThat(retry.await(30, TimeUnit.SECONDS)).isTrue();
                assertThat(reconnection.await(30, TimeUnit.SECONDS)).isTrue();
            }
        }
    }
}
