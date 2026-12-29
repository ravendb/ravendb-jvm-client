package net.ravendb.client.test.issues;

import net.ravendb.client.Constants;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.IndexDefinition;
import net.ravendb.client.documents.indexes.IndexResetMode;
import net.ravendb.client.documents.indexes.IndexType;
import net.ravendb.client.documents.operations.indexes.*;
import net.ravendb.client.exceptions.RavenException;
import net.ravendb.client.serverwide.DatabaseRecord;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class RavenDB_22036Test extends RemoteTestBase {

    private static final String INDEX_NAME = "Users/ByName";
    private static final String REPLACEMENT_INDEX_NAME = Constants.Documents.Indexing.SIDE_BY_SIDE_INDEX_NAME_PREFIX + INDEX_NAME;

    private Consumer<DatabaseRecord> customize = null;

    @Override
    protected void customizeDbRecord(DatabaseRecord dbRecord) {
        if (customize != null) {
            customize.accept(dbRecord);
        }
    }

    @Test
    public void testIfSideBySideIndexIsCreatedOnResetSideBySide() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putIndexAndStopIndexing(store);

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.SIDE_BY_SIDE));

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNotNull();
            assertIndexNamesCount(store, 2);

            startIndexingAndWait(store);

            assertIndexNamesCount(store, 1);
        }
    }

    @Test
    public void testIfSideBySideIndexIsNotCreatedOnResetInPlace() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putIndexAndStopIndexing(store);

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.IN_PLACE));

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNull();
            assertIndexNamesCount(store, 1);

            startIndexingAndWait(store);

            assertIndexNamesCount(store, 1);
        }
    }

    @Test
    public void testConsecutiveSideBySideResets() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putIndexAndStopIndexing(store);

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.SIDE_BY_SIDE));

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNotNull();
            assertIndexNamesCount(store, 2);

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.SIDE_BY_SIDE));

            assertIndexNamesCount(store, 2);

            startIndexingAndWait(store);

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNull();
            assertIndexNamesCount(store, 1);
        }
    }

    @Test
    public void testResetIndexOperationWithoutIndexResetModeParam() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putIndexAndStopIndexing(store);

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME));

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNull();
            assertIndexNamesCount(store, 1);

            startIndexingAndWait(store);

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNull();
            assertIndexNamesCount(store, 1);
        }
    }

    @Test
    public void testResetIndexOperationWithConfigurationOption() throws Exception {
        customize = record -> record.getSettings().put("Indexing.ResetMode", "SideBySide");

        try (IDocumentStore store = getDocumentStore()) {
            putIndexAndStopIndexing(store);

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME));

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNotNull();
            assertIndexNamesCount(store, 2);

            startIndexingAndWait(store);

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNull();
            assertIndexNamesCount(store, 1);
        } finally {
            customize = null;
        }
    }

    @Test
    public void testInPlaceResetOnIndexWithRunningSideBySide() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putIndexAndStopIndexing(store);

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.SIDE_BY_SIDE));

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNotNull();
            assertIndexNamesCount(store, 2);

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME));

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNotNull();
            assertIndexNamesCount(store, 2);

            startIndexingAndWait(store);

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNull();
            assertIndexNamesCount(store, 1);
        }
    }

    @Test
    public void testInPlaceResetOfRunningSideBySideIndex() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putIndexAndStopIndexing(store);

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.SIDE_BY_SIDE));

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNotNull();
            assertIndexNamesCount(store, 2);

            store.maintenance().send(new ResetIndexOperation(REPLACEMENT_INDEX_NAME));

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNotNull();
            assertIndexNamesCount(store, 2);

            startIndexingAndWait(store);

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNull();
            assertIndexNamesCount(store, 1);
        }
    }

    @Test
    public void testSideBySideResetOfRunningSideBySideIndex() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putIndexAndStopIndexing(store);

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME, IndexResetMode.SIDE_BY_SIDE));

            assertThat(store.maintenance().send(new GetIndexOperation(REPLACEMENT_INDEX_NAME))).isNotNull();
            assertIndexNamesCount(store, 2);

            assertThatThrownBy(() -> store.maintenance().send(new ResetIndexOperation(REPLACEMENT_INDEX_NAME, IndexResetMode.SIDE_BY_SIDE)))
                    .isInstanceOf(RavenException.class)
                    .hasMessageContaining("Index " + REPLACEMENT_INDEX_NAME + " is already a side-by-side running index.");
        }
    }

    private static void putIndexAndStopIndexing(IDocumentStore store) {
        IndexDefinition indexDefinition = new IndexDefinition();
        indexDefinition.setMaps(Collections.singleton("from user in docs.Users select new { user.FirstName }"));
        indexDefinition.setType(IndexType.MAP);
        indexDefinition.setName(INDEX_NAME);

        store.maintenance().send(new PutIndexesOperation(indexDefinition));

        store.maintenance().send(new StopIndexingOperation());
    }

    private void startIndexingAndWait(IDocumentStore store) {
        store.maintenance().send(new StartIndexingOperation());

        waitForIndexing(store);
    }

    private static void assertIndexNamesCount(IDocumentStore store, int expected) {
        assertThat(store.maintenance().send(new GetIndexNamesOperation(0, Integer.MAX_VALUE)))
                .hasSize(expected);
    }
}
