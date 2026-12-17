package net.ravendb.client.test.issues;

import net.ravendb.client.Constants;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.AbstractIndexCreationTask;
import net.ravendb.client.documents.indexes.IndexCreation;
import net.ravendb.client.documents.indexes.IndexDefinition;
import net.ravendb.client.documents.indexes.SearchEngineType;
import net.ravendb.client.documents.operations.indexes.GetIndexesOperation;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_22753Test extends RemoteTestBase {

    @Test
    public void mustSendSearchEngineType() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            IndexCreation.createIndexes(Collections.singletonList(new Users_ByName()), store);

            IndexDefinition[] indexDefinitions = store.maintenance().send(new GetIndexesOperation(0, 1));

            assertThat(indexDefinitions[0].getConfiguration())
                    .containsKey(Constants.Configuration.Indexes.INDEXING_STATIC_SEARCH_ENGINE_TYPE);
            assertThat(indexDefinitions[0].getConfiguration().get(Constants.Configuration.Indexes.INDEXING_STATIC_SEARCH_ENGINE_TYPE))
                    .isEqualTo("Corax");
        }
    }

    public static class Users_ByName extends AbstractIndexCreationTask {
        public Users_ByName() {
            map = "from u in docs.Users select new { Name = u.name, LastName = u.lastName }";

            searchEngineType = SearchEngineType.CORAX;
        }
    }
}
