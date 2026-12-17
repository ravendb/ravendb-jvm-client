package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.AbstractIndexCreationTask;
import net.ravendb.client.documents.indexes.AbstractIndexCreationTaskBase;
import net.ravendb.client.documents.indexes.AbstractMultiMapIndexCreationTask;
import net.ravendb.client.documents.indexes.FieldStorage;
import net.ravendb.client.documents.indexes.IndexState;
import net.ravendb.client.documents.indexes.IndexStats;
import net.ravendb.client.documents.operations.GetStatisticsOperation;
import net.ravendb.client.documents.operations.ToggleDatabasesStateOperation;
import net.ravendb.client.documents.operations.indexes.DisableIndexOperation;
import net.ravendb.client.documents.operations.indexes.GetIndexStatisticsOperation;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.exceptions.database.DatabaseDisabledException;
import net.ravendb.client.serverwide.DatabaseRecord;
import org.apache.commons.io.FileUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

public class RavenDB_22196Test extends RemoteTestBase {

    // C# unloads the database through server internals (DatabasesLandlord.UnloadDirectly) on a database
    // that is not running in memory. The client-side equivalent: keep the database on disk
    // (RunInMemory=false + DataDir in the database record) and disable/enable it, which unloads and reloads it.

    private Path dataDir;

    @Override
    protected void customizeDbRecord(DatabaseRecord dbRecord) {
        if (dataDir != null) {
            dbRecord.getSettings().put("RunInMemory", "false");
            dbRecord.getSettings().put("DataDir", dataDir.toString());
        }
    }

    @AfterEach
    public void cleanupDataDir() {
        if (dataDir != null) {
            FileUtils.deleteQuietly(dataDir.toFile());
            dataDir = null;
        }
    }

    static Stream<Arguments> testMatrix() {
        return Stream.of(
                Arguments.of(true, true),
                Arguments.of(true, false),
                Arguments.of(false, true),
                Arguments.of(false, false));
    }

    @ParameterizedTest
    @MethodSource("testMatrix")
    public void singleCollectionLoadTest(boolean disableIndex, boolean turnOffDatabase) throws Exception {
        try (IDocumentStore store = arrange(new SingleCollectionLoad(), disableIndex, turnOffDatabase)) {
            IndexStats indexStats = store.maintenance().send(new GetIndexStatisticsOperation("SingleCollectionLoad"));
            assertThat(indexStats).isNotNull();
            assertThat(indexStats.getReferencedCollections())
                    .isNotNull()
                    .containsExactly("Item2s");
        }
    }

    @ParameterizedTest
    @MethodSource("testMatrix")
    public void multipleCollectionLoadTest(boolean disableIndex, boolean turnOffDatabase) throws Exception {
        try (IDocumentStore store = arrange(new MultipleCollectionLoad(), disableIndex, turnOffDatabase)) {
            IndexStats indexStats = store.maintenance().send(new GetIndexStatisticsOperation("MultipleCollectionLoad"));
            assertThat(indexStats).isNotNull();
            assertThat(indexStats.getReferencedCollections())
                    .isNotNull()
                    .hasSize(2)
                    .contains("Item2s", "Item3s");
        }
    }

    @ParameterizedTest
    @MethodSource("testMatrix")
    public void multiMapLoadTest(boolean disableIndex, boolean turnOffDatabase) throws Exception {
        try (IDocumentStore store = arrange(new MultiMapLoad(), disableIndex, turnOffDatabase)) {
            IndexStats indexStats = store.maintenance().send(new GetIndexStatisticsOperation("MultiMapLoad"));
            assertThat(indexStats).isNotNull();
            assertThat(indexStats.getReferencedCollections())
                    .isNotNull()
                    .hasSize(2)
                    .contains("Item2s", "Item3s");
        }
    }

    @ParameterizedTest
    @MethodSource("testMatrix")
    public void multiMapLoadWithRepetitionTest(boolean disableIndex, boolean turnOffDatabase) throws Exception {
        try (IDocumentStore store = arrange(new MultiMapLoadWithRepetition(), disableIndex, turnOffDatabase)) {
            IndexStats indexStats = store.maintenance().send(new GetIndexStatisticsOperation("MultiMapLoadWithRepetition"));
            assertThat(indexStats).isNotNull();
            assertThat(indexStats.getReferencedCollections())
                    .isNotNull()
                    .containsExactly("Item3s");
        }
    }

    private IDocumentStore arrange(AbstractIndexCreationTaskBase<?> index, boolean disableIndex, boolean turnOffDatabase) throws Exception {
        dataDir = turnOffDatabase ? Files.createTempDirectory("RavenDB_22196") : null;

        IDocumentStore store = getDocumentStore();
        try {
            index.execute(store);

            try (IDocumentSession session = store.openSession()) {
                session.store(new Item1("item2/1", "item3/1", "Item1/1"), "item1/1");
                session.store(new Item2("item2/1", "item3/1"), "item2/1");
                session.store(new Item3("item2/1", "item3/1"), "item3/1");
                session.saveChanges();
            }

            waitForIndexing(store);

            if (disableIndex) {
                store.maintenance().send(new DisableIndexOperation(index.getIndexName()));
            }

            if (turnOffDatabase) {
                unloadDatabase(store);

                if (disableIndex) {
                    // the database was reloaded from disk, so the index must still be disabled
                    IndexStats indexStats = store.maintenance().send(new GetIndexStatisticsOperation(index.getIndexName()));
                    assertThat(indexStats.getState()).isEqualTo(IndexState.DISABLED);
                }
            }

            return store;
        } catch (Exception | AssertionError e) {
            store.close();
            throw e;
        }
    }

    private static void unloadDatabase(IDocumentStore store) throws InterruptedException {
        store.maintenance().server().send(new ToggleDatabasesStateOperation(store.getDatabase(), true));
        waitForDatabaseState(store, true);

        store.maintenance().server().send(new ToggleDatabasesStateOperation(store.getDatabase(), false));
        waitForDatabaseState(store, false);
    }

    private static void waitForDatabaseState(IDocumentStore store, boolean disabled) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < deadline) {
            try {
                store.maintenance().send(new GetStatisticsOperation());
                if (!disabled) {
                    return;
                }
            } catch (DatabaseDisabledException e) {
                if (disabled) {
                    return;
                }
            }

            Thread.sleep(100);
        }

        fail("Database " + store.getDatabase() + " did not become " + (disabled ? "disabled" : "enabled"));
    }

    public static class Item1 {
        private String refId2;
        private String refId3;
        private String prop;

        public Item1() {
        }

        public Item1(String refId2, String refId3, String prop) {
            this.refId2 = refId2;
            this.refId3 = refId3;
            this.prop = prop;
        }

        public String getRefId2() {
            return refId2;
        }

        public void setRefId2(String refId2) {
            this.refId2 = refId2;
        }

        public String getRefId3() {
            return refId3;
        }

        public void setRefId3(String refId3) {
            this.refId3 = refId3;
        }

        public String getProp() {
            return prop;
        }

        public void setProp(String prop) {
            this.prop = prop;
        }
    }

    public static class Item2 {
        private String refId;
        private String prop;

        public Item2() {
        }

        public Item2(String refId, String prop) {
            this.refId = refId;
            this.prop = prop;
        }

        public String getRefId() {
            return refId;
        }

        public void setRefId(String refId) {
            this.refId = refId;
        }

        public String getProp() {
            return prop;
        }

        public void setProp(String prop) {
            this.prop = prop;
        }
    }

    public static class Item3 extends Item2 {
        public Item3() {
        }

        public Item3(String refId, String prop) {
            super(refId, prop);
        }
    }

    public static class SingleCollectionLoad extends AbstractIndexCreationTask {
        public SingleCollectionLoad() {
            map = "from doc in docs.Item1s " +
                    "let loadDocument = LoadDocument(doc.refId2, \"Item2s\") " +
                    "select new { Current = doc.prop, Loaded2 = loadDocument.prop }";
            storeAllFields(FieldStorage.YES);
        }
    }

    public static class MultipleCollectionLoad extends AbstractIndexCreationTask {
        public MultipleCollectionLoad() {
            map = "from doc in docs.Item1s " +
                    "let loadDocument = LoadDocument(doc.refId2, \"Item2s\") " +
                    "let loadDocument2 = LoadDocument(doc.refId3, \"Item3s\") " +
                    "select new { Current = doc.prop, Loaded2 = loadDocument.prop, Loaded3 = loadDocument2.prop }";
            storeAllFields(FieldStorage.YES);
        }
    }

    public static class MultiMapLoad extends AbstractMultiMapIndexCreationTask {
        public MultiMapLoad() {
            addMap("from doc in docs.Item1s " +
                    "let loadDocument3 = LoadDocument(doc.refId2, \"Item2s\") " +
                    "select new { Current = doc.prop, Loaded = loadDocument3.prop }");

            addMap("from doc in docs.Item2s " +
                    "let loadDocument = LoadDocument(doc.refId, \"Item3s\") " +
                    "select new { Current = doc.prop, Loaded = loadDocument.prop }");

            storeAllFields(FieldStorage.YES);
        }
    }

    public static class MultiMapLoadWithRepetition extends AbstractMultiMapIndexCreationTask {
        public MultiMapLoadWithRepetition() {
            addMap("from doc in docs.Item1s " +
                    "let loadDocument3 = LoadDocument(doc.refId2, \"Item3s\") " +
                    "select new { Current = doc.prop, Loaded = loadDocument3.prop }");

            addMap("from doc in docs.Item2s " +
                    "let loadDocument = LoadDocument(doc.refId, \"Item3s\") " +
                    "select new { Current = doc.prop, Loaded = loadDocument.prop }");

            storeAllFields(FieldStorage.YES);
        }
    }
}
