package net.ravendb.client.test.issues;

import com.google.common.collect.Sets;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.AbstractJavaScriptIndexCreationTask;
import net.ravendb.client.documents.indexes.FieldIndexing;
import net.ravendb.client.documents.indexes.FieldStorage;
import net.ravendb.client.documents.indexes.IndexFieldOptions;
import net.ravendb.client.documents.session.IDocumentSession;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_26921Test extends RemoteTestBase {

    @ParameterizedTest
    @ValueSource(strings = { "qui*", "*ick", "*ic*" })
    public void prefixSuffixSearchOperatorStaticField(String query) throws Exception {
        testExecutor(new MyDocsStaticField(), query);
    }

    @ParameterizedTest
    @ValueSource(strings = { "qui*", "*ick", "*ic*" })
    public void prefixSuffixSearchOperatorDynamicField(String query) throws Exception {
        testExecutor(new MyDocsDynamicField(), query);
    }

    private void testExecutor(AbstractJavaScriptIndexCreationTask index, String query) throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                MyDoc doc = new MyDoc();
                doc.setName("The quick brown fox jumps over the lazy dog");
                session.store(doc);
                session.saveChanges();
            }

            index.execute(store);
            waitForIndexing(store);

            try (IDocumentSession session = store.openSession()) {
                List<MyDoc> results = session.query(MyDoc.class, index.getClass())
                        .search("customFieldName", query)
                        .toList();

                assertThat(results)
                        .hasSize(1);
            }
        }
    }

    public static class MyDoc {
        private String id;
        private String name;
        private String customFieldName;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getCustomFieldName() {
            return customFieldName;
        }

        public void setCustomFieldName(String customFieldName) {
            this.customFieldName = customFieldName;
        }
    }

    public static class MyDocsStaticField extends AbstractJavaScriptIndexCreationTask {
        public MyDocsStaticField() {
            setMaps(Sets.newHashSet("map('MyDocs', function (doc) { return { customFieldName: doc.name }; })"));

            IndexFieldOptions options = new IndexFieldOptions();
            options.setIndexing(FieldIndexing.SEARCH);
            options.setStorage(FieldStorage.NO);
            setFields(Collections.singletonMap("customFieldName", options));
        }
    }

    public static class MyDocsDynamicField extends AbstractJavaScriptIndexCreationTask {
        public MyDocsDynamicField() {
            setMaps(Sets.newHashSet("map('MyDocs', function (doc) {\n" +
                    "    return {\n" +
                    "        _: createField('customFieldName', doc.name, { indexing: 'Search', storage: false, termVector: null })\n" +
                    "    };\n" +
                    "})"));
        }
    }
}
