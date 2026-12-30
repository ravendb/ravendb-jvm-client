package net.ravendb.client.test.client.bulkInsert;

import net.ravendb.client.Constants;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.BulkInsertTestingHooks;
import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.bulkInsert.BulkInsertOptions;
import net.ravendb.client.documents.operations.GetStatisticsOperation;
import net.ravendb.client.documents.operations.backups.CompressionLevel;
import net.ravendb.client.documents.session.BulkInsertOnProgressEventArgs;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.exceptions.BulkInsertInvalidOperationException;
import net.ravendb.client.exceptions.documents.bulkinsert.BulkInsertAbortedException;
import net.ravendb.client.exceptions.documents.bulkinsert.BulkInsertProtocolViolationException;
import net.ravendb.client.http.HttpCompressionAlgorithm;
import net.ravendb.client.infrastructure.entities.User;
import net.ravendb.client.json.MetadataAsDictionary;
import net.ravendb.client.primitives.EventHandler;
import net.ravendb.client.primitives.NetISO8601Utils;
import net.ravendb.client.serverwide.DatabaseRecord;
import net.ravendb.client.serverwide.operations.CreateDatabaseOperation;
import net.ravendb.client.serverwide.operations.DeleteDatabasesOperation;
import org.apache.commons.lang3.time.DateUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;

public class BulkInsertsTest extends RemoteTestBase {

    private HttpCompressionAlgorithm compressionAlgorithm;

    @Override
    protected void customizeStore(DocumentStore store) {
        store.getConventions().setDisableTopologyUpdates(true);
        if (compressionAlgorithm != null) {
            store.getConventions().setHttpCompressionAlgorithm(compressionAlgorithm);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "NO_COMPRESSION, Gzip",
            "NO_COMPRESSION, Zstd",
            "OPTIMAL, Gzip",
            "OPTIMAL, Zstd"
    })
    public void simple_Bulk_Insert(CompressionLevel compressionLevel, HttpCompressionAlgorithm compressionAlgorithm) throws Exception {
        simpleBulkInsert(false, compressionLevel, compressionAlgorithm);
    }

    @ParameterizedTest
    @CsvSource({
            "NO_COMPRESSION, Gzip",
            "NO_COMPRESSION, Zstd",
            "OPTIMAL, Gzip",
            "OPTIMAL, Zstd"
    })
    public void simple_Bulk_Insert_With_Ssl(CompressionLevel compressionLevel, HttpCompressionAlgorithm compressionAlgorithm) throws Exception {
        simpleBulkInsert(true, compressionLevel, compressionAlgorithm);
    }

    private void simpleBulkInsert(boolean useSsl, CompressionLevel compressionLevel, HttpCompressionAlgorithm compressionAlgorithm) throws Exception {
        this.compressionAlgorithm = compressionAlgorithm;

        try (IDocumentStore store = useSsl ? getSecuredDocumentStore() : getDocumentStore()) {
            BulkInsertOptions options = new BulkInsertOptions();
            options.setCompressionLevel(compressionLevel);

            try (BulkInsertOperation bulkInsert = store.bulkInsert(options)) {
                for (int i = 0; i < 1000; i++) {
                    FooBar fooBar = new FooBar();
                    fooBar.setName("foobar/" + i);
                    bulkInsert.store(fooBar, "FooBars/" + i);
                }
            }

            try (IDocumentSession session = store.openSession()) {
                assertThat(session.advanced().loadStartingWith(FooBar.class, "FooBars/", null, 0, 1000))
                        .hasSize(1000);
            }
        }
    }

    @Test
    public void bulk_Insert_Should_Throw_On_StoreAsync_Concurrent_Calls() throws Exception {
        int numberOfCalls = 32;
        ExecutorService executor = Executors.newFixedThreadPool(numberOfCalls);

        try (IDocumentStore store = getDocumentStore()) {
            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                CountDownLatch start = new CountDownLatch(1);
                List<Future<?>> calls = new ArrayList<>();
                for (int i = 0; i < numberOfCalls; i++) {
                    User user = new User();
                    user.setId("myTest/");
                    calls.add(executor.submit(() -> {
                        start.await();
                        bulkInsert.store(user);
                        return null;
                    }));
                }
                start.countDown();

                List<Throwable> errors = new ArrayList<>();
                for (Future<?> call : calls) {
                    try {
                        call.get(30, TimeUnit.SECONDS);
                    } catch (ExecutionException e) {
                        errors.add(e.getCause());
                    }
                }

                assertThat(errors)
                        .isNotEmpty()
                        .allSatisfy(e -> assertThat(e)
                                .isExactlyInstanceOf(BulkInsertInvalidOperationException.class)
                                .hasMessageContaining("Bulk Insert store methods cannot be executed concurrently"));
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void simpleBulkInsertShouldWork() throws Exception {

        FooBar fooBar1 = new FooBar();
        fooBar1.setName("John Doe");

        FooBar fooBar2 = new FooBar();
        fooBar2.setName("Jane Doe");

        FooBar fooBar3 = new FooBar();
        fooBar3.setName("Mega John");

        FooBar fooBar4 = new FooBar();
        fooBar4.setName("Mega Jane");

        try (IDocumentStore store = getDocumentStore()) {

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                bulkInsert.store(fooBar1);
                bulkInsert.store(fooBar2);
                bulkInsert.store(fooBar3);
                bulkInsert.store(fooBar4);
            }

            try (IDocumentSession session = store.openSession()) {
                FooBar doc1 = session.load(FooBar.class, "FooBars/1-A");
                FooBar doc2 = session.load(FooBar.class, "FooBars/2-A");
                FooBar doc3 = session.load(FooBar.class, "FooBars/3-A");
                FooBar doc4 = session.load(FooBar.class, "FooBars/4-A");

                assertThat(doc1)
                        .isNotNull();
                assertThat(doc2)
                        .isNotNull();
                assertThat(doc3)
                        .isNotNull();
                assertThat(doc4)
                        .isNotNull();

                assertThat(doc1.getName())
                        .isEqualTo("John Doe");
                assertThat(doc2.getName())
                        .isEqualTo("Jane Doe");
                assertThat(doc3.getName())
                        .isEqualTo("Mega John");
                assertThat(doc4.getName())
                        .isEqualTo("Mega Jane");

            }
        }

    }

    @Test
    public void canBulkInsertOnStoreWithoutTopologyUpdates() throws Exception {
        FooBar fooBar1 = new FooBar();
        fooBar1.setName("John Doe");

        try (IDocumentStore store = getDocumentStore()) {

            try (DocumentStore innerStore = new DocumentStore(store.getUrls(), store.getDatabase())) {
                innerStore.getConventions().setDisableTopologyUpdates(true);
                innerStore.initialize();

                try (BulkInsertOperation bulkInsert = innerStore.bulkInsert()) {
                    bulkInsert.store(fooBar1);
                }

                try (IDocumentSession session = innerStore.openSession()) {
                    FooBar doc1 = session.load(FooBar.class, "FooBars/1-A");

                    assertThat(doc1)
                            .isNotNull();
                }
            }
        }
    }

    @Test
    public void killedToEarly() {
        assertThatThrownBy(() -> {
            try (IDocumentStore store = getDocumentStore()) {
                try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                    bulkInsert.store(new FooBar());
                    bulkInsert.abort();
                    bulkInsert.store(new FooBar());
                }
            }
        }).isExactlyInstanceOf(BulkInsertAbortedException.class);
    }

    @Test
    public void shouldNotAcceptIdsEndingWithPipeLine() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                assertThatThrownBy(() -> bulkInsert.store(new FooBar(), "foobars|")).isExactlyInstanceOf(UnsupportedOperationException.class)
                    .hasMessageContaining("Document ids cannot end with '|', but was called with foobars|");
            }
        }
    }

    @Test
    public void canModifyMetadataWithBulkInsert() throws Exception {
        String expirationDate = NetISO8601Utils.format(DateUtils.addYears(new Date(), 1), true);

        try (IDocumentStore store = getDocumentStore()) {
            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                FooBar fooBar = new FooBar();
                fooBar.setName("Jon Show");
                MetadataAsDictionary metadata = new MetadataAsDictionary();
                metadata.put(Constants.Documents.Metadata.EXPIRES, expirationDate);

                bulkInsert.store(fooBar, metadata);
            }

            try (IDocumentSession session = store.openSession()) {
                FooBar entity = session.load(FooBar.class, "FooBars/1-A");
                Object metadataExpirationDate = session.advanced().getMetadataFor(entity).get(Constants.Documents.Metadata.EXPIRES);
                assertThat(metadataExpirationDate)
                        .isEqualTo(expirationDate);
            }
        }
    }


    @Test
    public void bulkInsertShouldKeepNonAsciiCharacters() throws Exception {
        String name = "ש é 日本 \uD83D\uDE00";
        String id = "foobars/שלום";

        try (IDocumentStore store = getDocumentStore()) {
            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                FooBar fooBar = new FooBar();
                fooBar.setName(name);
                bulkInsert.store(fooBar, id);
            }

            try (IDocumentSession session = store.openSession()) {
                List<FooBar> docs = session.query(FooBar.class)
                        .waitForNonStaleResults()
                        .toList();
                assertThat(docs)
                        .hasSize(1);
                assertThat(session.advanced().getDocumentId(docs.get(0)))
                        .isEqualTo(id);
                assertThat(docs.get(0).getName())
                        .isEqualTo(name);
            }
        }
    }

    @Test
    public void streamExposerDoneShouldThrowOnlyWhenAlreadyDone() {
        BulkInsertOperation.BulkInsertStreamExposerContent streamExposer = new BulkInsertOperation.BulkInsertStreamExposerContent();

        streamExposer.done();

        assertThatThrownBy(streamExposer::done)
                .isInstanceOf(BulkInsertProtocolViolationException.class);
    }

    @Test
    public void streamExposerDoneShouldThrowWithTheStreamErrorAsCause() {
        BulkInsertOperation.BulkInsertStreamExposerContent streamExposer = new BulkInsertOperation.BulkInsertStreamExposerContent();
        IllegalStateException streamError = new IllegalStateException("stream failed");

        streamExposer.errorOnProcessingRequest(streamError);

        assertThatThrownBy(streamExposer::done)
                .isInstanceOf(BulkInsertProtocolViolationException.class)
                .hasCause(streamError);
    }

    @Test
    public void streamExposerDoneAfterCloseShouldThrowWithoutCause() throws Exception {
        BulkInsertOperation.BulkInsertStreamExposerContent streamExposer = new BulkInsertOperation.BulkInsertStreamExposerContent();

        streamExposer.close();

        assertThatThrownBy(streamExposer::done)
                .isInstanceOf(BulkInsertProtocolViolationException.class)
                .hasNoCause();
    }

    @Test
    public void storeAfterCloseShouldThrow() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            BulkInsertOperation bulkInsert = store.bulkInsert();
            bulkInsert.store(new FooBar(), "foobars/1");
            bulkInsert.close();

            CompletableFuture<Void> storeAfterClose = CompletableFuture.runAsync(() -> bulkInsert.store(new FooBar(), "foobars/2"));

            assertThatThrownBy(() -> storeAfterClose.get(30, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .hasCauseInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    public void storeWaitingForTheStreamLockBeforeCloseShouldBeWritten() throws Exception {
        CountDownLatch inHeartbeat = new CountDownLatch(1);
        CountDownLatch releaseHeartbeat = new CountDownLatch(1);

        BulkInsertTestingHooks testing = new BulkInsertTestingHooks()
                .setOverrideHeartbeatCheckInterval(1000)
                .setOnSendHeartBeatDoBulkStore(() -> {
            inHeartbeat.countDown();
            try {
                releaseHeartbeat.await();
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        });

        try (IDocumentStore store = getDocumentStore()) {
            CompletableFuture<Void> storeTask = new CompletableFuture<>();
            CompletableFuture<Void> closeTask = new CompletableFuture<>();
            BulkInsertOperation bulkInsert = testing.bulkInsert(store, null);
            try {
                assertThat(inHeartbeat.await(30, TimeUnit.SECONDS))
                        .isTrue();

                Thread storeThread = new Thread(() -> {
                    try {
                        bulkInsert.store(new FooBar(), "foobars/1");
                        storeTask.complete(null);
                    } catch (Throwable e) {
                        storeTask.completeExceptionally(e);
                    }
                });
                storeThread.setDaemon(true);
                storeThread.start();
                waitUntilWaiting(storeThread);

                Thread closeThread = new Thread(() -> {
                    try {
                        bulkInsert.close();
                        closeTask.complete(null);
                    } catch (Throwable e) {
                        closeTask.completeExceptionally(e);
                    }
                });
                closeThread.setDaemon(true);
                closeThread.start();
                waitUntilWaiting(closeThread);
            } finally {
                releaseHeartbeat.countDown();
            }

            storeTask.get(30, TimeUnit.SECONDS);
            closeTask.get(30, TimeUnit.SECONDS);

            try (IDocumentSession session = store.openSession()) {
                assertThat(session.load(FooBar.class, "foobars/1"))
                        .isNotNull();
            }
        }
    }

    @Test
    public void storeShouldThrowWhenTheBulkInsertRequestFailsBeforeSending() throws Exception {
        try (DocumentStore store = getDocumentStore()) {
            store.getRequestExecutor().addOnBeforeRequestListener((sender, event) -> {
                if (event.getUrl().contains("/bulk_insert")) {
                    throw new IllegalStateException("request failed before sending");
                }
            });

            BulkInsertOperation bulkInsert = store.bulkInsert();
            CompletableFuture<Void> storeTask = CompletableFuture.runAsync(() -> bulkInsert.store(new FooBar(), "foobars/1"));

            assertThatThrownBy(() -> storeTask.get(30, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .hasRootCauseMessage("request failed before sending");
        }
    }

    @Test
    public void closeShouldThrowTheBulkInsertRequestErrorAsTheCause() throws Exception {
        try (DocumentStore store = getDocumentStore()) {
            store.getRequestExecutor().addOnBeforeRequestListener((sender, event) -> {
                if (event.getUrl().contains("/bulk_insert")) {
                    throw new IllegalStateException("request failed before sending");
                }
            });

            BulkInsertOperation bulkInsert = store.bulkInsert();
            assertThatThrownBy(() -> bulkInsert.store(new FooBar(), "foobars/1"))
                    .isNotNull();

            assertThatThrownBy(bulkInsert::close)
                    .isExactlyInstanceOf(BulkInsertAbortedException.class)
                    .satisfies(e -> assertThat(e.getCause())
                            .isNotInstanceOf(ExecutionException.class)
                            .isNotNull());
        }
    }

    private static void waitUntilWaiting(Thread thread) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 30_000;
        while (thread.getState() != Thread.State.WAITING) {
            assertThat(System.currentTimeMillis())
                    .isLessThan(deadline);
            Thread.sleep(10);
        }
    }

    @Test
    public void rejectedConcurrentStoreShouldNotClearConcurrencyCheck() throws Exception {
        CountDownLatch inGetter = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        try (IDocumentStore store = getDocumentStore()) {
            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                BlockingFooBar blocking = new BlockingFooBar(inGetter, release);
                CompletableFuture<Void> first = CompletableFuture.runAsync(() -> bulkInsert.store(blocking, "foobars/1"));

                try {
                    assertThat(inGetter.await(30, TimeUnit.SECONDS))
                            .isTrue();

                    assertThatThrownBy(() -> bulkInsert.store(new FooBar(), "foobars/2"))
                            .isInstanceOf(BulkInsertInvalidOperationException.class);

                    CompletableFuture<Void> third = CompletableFuture.runAsync(() -> bulkInsert.store(new FooBar(), "foobars/3"));
                    assertThatThrownBy(() -> third.get(10, TimeUnit.SECONDS))
                            .hasCauseInstanceOf(BulkInsertInvalidOperationException.class);
                } finally {
                    release.countDown();
                }

                first.get(30, TimeUnit.SECONDS);
            }
        }
    }

    @Test
    public void removeOnProgressShouldStopInvokingTheRemovedHandler() throws Exception {
        List<String> removedHandlerIds = new CopyOnWriteArrayList<>();
        List<String> keptHandlerIds = new CopyOnWriteArrayList<>();

        EventHandler<BulkInsertOnProgressEventArgs> removedHandler =
                (sender, event) -> removedHandlerIds.add(event.getProgress().getLastProcessedId());

        try (IDocumentStore store = getDocumentStore()) {
            // only the first document is flushed immediately, so subscribe before it is sent
            store.changes(store.getDatabase(), "A").ensureConnectedNow();

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                bulkInsert.addOnProgress(removedHandler);
                bulkInsert.addOnProgress((sender, event) -> keptHandlerIds.add(event.getProgress().getLastProcessedId()));
                bulkInsert.removeOnProgress(removedHandler);

                int i = 0;
                long deadline = System.currentTimeMillis() + 30_000;

                while (keptHandlerIds.isEmpty() && System.currentTimeMillis() < deadline) {
                    FooBar fooBar = new FooBar();
                    fooBar.setName("FooBar/" + i++);
                    bulkInsert.store(fooBar);
                    Thread.sleep(200);
                }
            }

            assertThat(keptHandlerIds)
                    .isNotEmpty();
            assertThat(removedHandlerIds)
                    .isEmpty();
        }
    }

    @Test
    public void canBulkInsertToDatabaseWithOptions() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            String dbName = store.getDatabase() + "_bulk";
            store.maintenance().server().send(new CreateDatabaseOperation(new DatabaseRecord(dbName)));

            try {
                FooBar fooBar = new FooBar();
                fooBar.setName("John Doe");

                BulkInsertOptions options = new BulkInsertOptions();
                options.setSkipOverwriteIfUnchanged(true);

                try (BulkInsertOperation bulkInsert = store.bulkInsert(dbName, options)) {
                    bulkInsert.store(fooBar, "foobars/1");
                }

                Long lastEtag = store.maintenance().forDatabase(dbName).send(new GetStatisticsOperation()).getLastDocEtag();

                try (BulkInsertOperation bulkInsert = store.bulkInsert(dbName, options)) {
                    bulkInsert.store(fooBar, "foobars/1");
                }

                assertThat(store.maintenance().forDatabase(dbName).send(new GetStatisticsOperation()).getLastDocEtag())
                        .isEqualTo(lastEtag);

                try (IDocumentSession session = store.openSession(dbName)) {
                    FooBar loaded = session.load(FooBar.class, "foobars/1");
                    assertThat(loaded)
                            .isNotNull();
                    assertThat(loaded.getName())
                            .isEqualTo("John Doe");
                }

                try (IDocumentSession session = store.openSession()) {
                    assertThat(session.load(FooBar.class, "foobars/1"))
                            .isNull();
                }
            } finally {
                store.maintenance().server().send(new DeleteDatabasesOperation(dbName, true));
            }
        }
    }

    public static class BlockingFooBar {
        private final CountDownLatch inGetter;
        private final CountDownLatch release;

        public BlockingFooBar(CountDownLatch inGetter, CountDownLatch release) {
            this.inGetter = inGetter;
            this.release = release;
        }

        public String getName() throws InterruptedException {
            inGetter.countDown();
            release.await();
            return "blocking";
        }
    }

    public static class FooBar {
        private String name;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }
}
