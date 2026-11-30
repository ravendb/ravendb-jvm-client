package net.ravendb.client.test.issues;

import com.google.common.collect.Sets;
import net.ravendb.client.Constants;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.IndexDefinition;
import net.ravendb.client.documents.indexes.IndexResetMode;
import net.ravendb.client.documents.indexes.IndexType;
import net.ravendb.client.documents.operations.indexes.GetIndexNamesOperation;
import net.ravendb.client.documents.operations.indexes.GetIndexOperation;
import net.ravendb.client.documents.operations.indexes.PutIndexesOperation;
import net.ravendb.client.documents.operations.indexes.ResetIndexOperation;
import net.ravendb.client.documents.operations.indexes.StartIndexingOperation;
import net.ravendb.client.documents.operations.indexes.StopIndexingOperation;
import net.ravendb.client.exceptions.RavenException;
import net.ravendb.client.infrastructure.EnableOnServer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnableOnServer(thresholdVersion = "6.2")
public class RavenDB_22036Test extends RemoteTestBase {

    private static final String INDEX_NAME = "Users/ByName";
    private static final String SIDE_BY_SIDE_INDEX_NAME = Constants.Documents.Indexing.SIDE_BY_SIDE_INDEX_NAME_PREFIX + INDEX_NAME;

    private static void putUsersByNameIndex(IDocumentStore store) {
        IndexDefinition indexDefinition = new IndexDefinition();
        indexDefinition.setMaps(Sets.newHashSet("from user in docs.Users select new { user.FirstName }"));
        indexDefinition.setType(IndexType.MAP);
        indexDefinition.setName(INDEX_NAME);
        store.maintenance().send(new PutIndexesOperation(indexDefinition));
    }

    private static void assertIndexNamesCount(IDocumentStore store, int expected) {
        assertThat(store.maintenance().send(new GetIndexNamesOperation(0, Integer.MAX_VALUE)))
                .hasSize(expected);
    }

    @Test
    public void testIfSideBySideIndexIsCreatedOnResetSideBySide() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putUsersByNameIndex(store);

            store.maintenance().send(new StopIndexingOperation());

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.SIDE_BY_SIDE));

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNotNull();

            assertIndexNamesCount(store, 2);

            store.maintenance().send(new StartIndexingOperation());

            waitForIndexing(store);

            assertIndexNamesCount(store, 1);
        }
    }

    @Test
    public void testIfSideBySideIndexIsNotCreatedOnResetInPlace() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putUsersByNameIndex(store);

            store.maintenance().send(new StopIndexingOperation());

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.IN_PLACE));

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNull();

            assertIndexNamesCount(store, 1);

            store.maintenance().send(new StartIndexingOperation());

            waitForIndexing(store);

            assertIndexNamesCount(store, 1);
        }
    }

    @Test
    public void testConsecutiveSideBySideResets() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putUsersByNameIndex(store);

            store.maintenance().send(new StopIndexingOperation());

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.SIDE_BY_SIDE));

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNotNull();

            assertIndexNamesCount(store, 2);

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.SIDE_BY_SIDE));

            assertIndexNamesCount(store, 2);

            store.maintenance().send(new StartIndexingOperation());

            waitForIndexing(store);

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNull();

            assertIndexNamesCount(store, 1);
        }
    }

    @Test
    public void testResetIndexOperationWithoutIndexResetModeParam() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putUsersByNameIndex(store);

            store.maintenance().send(new StopIndexingOperation());

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME));

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNull();

            assertIndexNamesCount(store, 1);

            store.maintenance().send(new StartIndexingOperation());

            waitForIndexing(store);

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNull();

            assertIndexNamesCount(store, 1);
        }
    }

    @Test
    public void testResetIndexOperationWithConfigurationOption() throws Exception {
        try (IDocumentStore store = getDocumentStore("test_db", false, null,
                record -> record.getSettings().put("Indexing.ResetMode", "SideBySide"))) {
            putUsersByNameIndex(store);

            store.maintenance().send(new StopIndexingOperation());

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME));

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNotNull();

            assertIndexNamesCount(store, 2);

            store.maintenance().send(new StartIndexingOperation());

            waitForIndexing(store);

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNull();

            assertIndexNamesCount(store, 1);
        }
    }

    @Test
    public void testInPlaceResetOnIndexWithRunningSideBySide() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putUsersByNameIndex(store);

            store.maintenance().send(new StopIndexingOperation());

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.SIDE_BY_SIDE));

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNotNull();

            assertIndexNamesCount(store, 2);

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME));

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNotNull();

            assertIndexNamesCount(store, 2);

            store.maintenance().send(new StartIndexingOperation());

            waitForIndexing(store);

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNull();

            assertIndexNamesCount(store, 1);
        }
    }

    @Test
    public void testInPlaceResetOfRunningSideBySideIndex() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putUsersByNameIndex(store);

            store.maintenance().send(new StopIndexingOperation());

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.SIDE_BY_SIDE));

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNotNull();

            assertIndexNamesCount(store, 2);

            store.maintenance().send(new ResetIndexOperation(SIDE_BY_SIDE_INDEX_NAME));

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNotNull();

            assertIndexNamesCount(store, 2);

            store.maintenance().send(new StartIndexingOperation());

            waitForIndexing(store);

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNull();

            assertIndexNamesCount(store, 1);
        }
    }

    @Test
    public void testSideBySideResetOfRunningSideBySideIndex() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putUsersByNameIndex(store);

            store.maintenance().send(new StopIndexingOperation());

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.SIDE_BY_SIDE));

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNotNull();

            assertIndexNamesCount(store, 2);

            assertThatThrownBy(() -> store.maintenance().send(new ResetIndexOperation(SIDE_BY_SIDE_INDEX_NAME, IndexResetMode.SIDE_BY_SIDE)))
                    .isExactlyInstanceOf(RavenException.class)
                    // C# also asserts ex.InnerException is InvalidOperationException; the Java ExceptionDispatcher
                    // only rebuilds Raven.Client.Exceptions.* (and System.TimeoutException) server types, so a
                    // server System.InvalidOperationException surfaces as a RavenException without a cause
                    // carrying the server error text
                    .hasMessageContaining("System.InvalidOperationException")
                    .hasMessageContaining("Index " + SIDE_BY_SIDE_INDEX_NAME + " is already a side-by-side running index.");
        }
    }
}
