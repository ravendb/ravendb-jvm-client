package net.ravendb.client.test.issues;

import com.google.common.collect.Sets;
import net.ravendb.client.Constants;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.IndexDefinition;
import net.ravendb.client.documents.operations.indexes.GetIndexNamesOperation;
import net.ravendb.client.documents.operations.indexes.GetIndexOperation;
import net.ravendb.client.documents.operations.indexes.PutIndexesOperation;
import net.ravendb.client.documents.operations.indexes.ResetIndexOperation;
import net.ravendb.client.documents.operations.indexes.StopIndexingOperation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_22036Test extends RemoteTestBase {

    private static final String INDEX_NAME = "Users/ByName";
    private static final String SIDE_BY_SIDE_INDEX_NAME = Constants.Documents.Indexing.SIDE_BY_SIDE_INDEX_NAME_PREFIX + INDEX_NAME;

    // Node passes IndexResetMode "InPlace" explicitly; the Java ResetIndexOperation has no mode
    // parameter, so this relies on the server default (in place)
    @Test
    public void doesNotCreateASideBySideIndexOnInPlaceReset() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            IndexDefinition indexDefinition = new IndexDefinition();
            indexDefinition.setName(INDEX_NAME);
            indexDefinition.setMaps(Sets.newHashSet("from user in docs.Users select new { user.FirstName }"));
            store.maintenance().send(new PutIndexesOperation(indexDefinition));

            store.maintenance().send(new StopIndexingOperation());

            store.maintenance().send(new ResetIndexOperation(INDEX_NAME));

            assertThat(store.maintenance().send(new GetIndexOperation(SIDE_BY_SIDE_INDEX_NAME)))
                    .isNull();
            assertThat(store.maintenance().send(new GetIndexNamesOperation(0, Integer.MAX_VALUE)))
                    .hasSize(1);
        }
    }
}
