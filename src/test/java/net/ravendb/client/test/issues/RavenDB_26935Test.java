package net.ravendb.client.test.issues;

import com.google.common.collect.Sets;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.AbstractJavaScriptIndexCreationTask;
import net.ravendb.client.documents.indexes.FieldIndexing;
import net.ravendb.client.documents.indexes.IndexFieldOptions;
import net.ravendb.client.documents.indexes.SearchEngineType;
import net.ravendb.client.documents.session.IDocumentSession;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_26935Test extends RemoteTestBase {

    @Test
    public void nonAsciiTermTruncationTest() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            new DocIndex().execute(store);

            try (IDocumentSession session = store.openSession()) {
                Doc doc1 = new Doc();
                doc1.setStrVal(StringUtils.repeat("a", 3000));
                session.store(doc1, "doc-1");

                Doc doc2 = new Doc();
                doc2.setStrVal("Jiří Krasnec");
                session.store(doc2, "doc-2");

                session.saveChanges();
            }

            waitForIndexing(store);

            try (IDocumentSession session = store.openSession()) {
                List<Doc> full = session.query(Doc.class, DocIndex.class)
                        .search("strVal", "krasnec")
                        .toList();

                List<Doc> truncated = session.query(Doc.class, DocIndex.class)
                        .search("strVal", "krasn")
                        .toList();

                assertThat(truncated)
                        .hasSize(0);
                assertThat(full)
                        .hasSize(1);
            }
        }
    }

    public static class Doc {
        private String id;
        private String strVal;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getStrVal() {
            return strVal;
        }

        public void setStrVal(String strVal) {
            this.strVal = strVal;
        }
    }

    public static class DocIndex extends AbstractJavaScriptIndexCreationTask {
        public DocIndex() {
            setMaps(Sets.newHashSet("map('Docs', function (doc) { return { id: doc.id, strVal: doc.strVal }; })"));

            IndexFieldOptions options = new IndexFieldOptions();
            options.setIndexing(FieldIndexing.SEARCH);
            setFields(Collections.singletonMap("strVal", options));

            setSearchEngineType(SearchEngineType.LUCENE);
        }
    }
}
