package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.BulkInsertTestingHooks;
import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.infrastructure.entities.User;
import net.ravendb.client.serverwide.DatabaseRecord;
import net.ravendb.client.serverwide.operations.DatabaseRecordBuilder;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_17745Test extends RemoteTestBase {

    private static final int READ_TIMEOUT = 5000;
    private static final Duration DELAY = Duration.ofSeconds(10);

    @Test
    public void bulkInsertWithDelay() throws Exception {
        try (DocumentStore store = getDocumentStore()) {
            bulkInsertWithDelay(store);
        }
    }

    @Test
    public void startStoreInTheMiddleOfAnHeartbeat() throws Exception {
        try (DocumentStore store = getDocumentStore()) {
            startStoreInTheMiddleOfAnHeartbeat(store);
        }
    }

    @Test
    public void bulkInsertWithDelaySharded() throws Exception {
        try (DocumentStore store = getDocumentStore("sharded_db", false, null, sharded("sharded_db"))) {
            bulkInsertWithDelay(store);
        }
    }

    @Test
    public void startStoreInTheMiddleOfAnHeartbeatSharded() throws Exception {
        try (DocumentStore store = getDocumentStore("sharded_db", false, null, sharded("sharded_db"))) {
            startStoreInTheMiddleOfAnHeartbeat(store);
        }
    }

    private static void bulkInsertWithDelay(DocumentStore store) throws Exception {
        AtomicInteger heartbeats = new AtomicInteger();
        BulkInsertTestingHooks testing = new BulkInsertTestingHooks()
                .setOverrideHeartbeatCheckInterval(READ_TIMEOUT)
                .setOnSendHeartBeatAfterFlush(heartbeats::incrementAndGet);

        try (BulkInsertOperation bulk = testing.bulkInsert(store, null)) {
            delayAndAssertHeartbeats(heartbeats);
            bulk.store(user("Daniel"), "users/1");
            bulk.store(user("Yael"), "users/2");

            delayAndAssertHeartbeats(heartbeats);
            bulk.store(user("Ido"), "users/3");

            delayAndAssertHeartbeats(heartbeats);
        }

        try (IDocumentSession session = store.openSession()) {
            assertUser(session, "users/1", "Daniel");
            assertUser(session, "users/2", "Yael");
            assertUser(session, "users/3", "Ido");
        }
    }

    // C# lowers the read timeout of the server to READ_TIMEOUT, so a missing heartbeat fails the bulk insert.
    // It can't be done for an external server, so check that enough heartbeats were sent to stay below that timeout.
    private static void delayAndAssertHeartbeats(AtomicInteger heartbeats) throws InterruptedException {
        int before = heartbeats.get();
        Thread.sleep(DELAY.toMillis());
        assertThat(heartbeats.get() - before)
                .isGreaterThanOrEqualTo((int) (DELAY.toMillis() / READ_TIMEOUT));
    }

    private static void startStoreInTheMiddleOfAnHeartbeat(DocumentStore store) throws Exception {
        CountDownLatch mre = new CountDownLatch(1);
        CountDownLatch heartbeatFlushed = new CountDownLatch(1);
        BulkInsertTestingHooks testing = new BulkInsertTestingHooks().setOverrideHeartbeatCheckInterval(READ_TIMEOUT);

        try (BulkInsertOperation bulk = testing.bulkInsert(store, null)) {
            testing.setOnSendHeartBeatAfterFlush(heartbeatFlushed::countDown);
            testing.setOnSendHeartBeatDoBulkStore(mre::countDown);

            assertThat(mre.await(DELAY.toMillis() * 3, TimeUnit.MILLISECONDS))
                    .isTrue();

            bulk.store(user("Daniel"), "users/1");

            assertThat(heartbeatFlushed.await(DELAY.toMillis(), TimeUnit.MILLISECONDS))
                    .isTrue();
        }

        try (IDocumentSession session = store.openSession()) {
            assertUser(session, "users/1", "Daniel");
        }
    }

    private static Consumer<DatabaseRecord> sharded(String database) {
        return record -> {
            DatabaseRecord databaseRecord = DatabaseRecordBuilder.create().sharded(database, b -> {
                b.addShard(1, s -> s.addNode("A"))
                        .addShard(2, s -> s.addNode("A"))
                        .orchestrator(o -> o.addNode("A"));
            }).toDatabaseRecord();

            record.setSharding(databaseRecord.getSharding());
        };
    }

    private static User user(String name) {
        User user = new User();
        user.setName(name);
        return user;
    }

    private static void assertUser(IDocumentSession session, String id, String name) {
        User user = session.load(User.class, id);
        assertThat(user)
                .isNotNull();
        assertThat(user.getName())
                .isEqualTo(name);
    }
}
