package net.ravendb.client.test.issues;

import com.google.common.collect.Sets;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.AbstractJavaScriptIndexCreationTask;
import net.ravendb.client.documents.operations.indexes.GetTermsOperation;
import net.ravendb.client.documents.session.IDocumentSession;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_18936Test extends RemoteTestBase {

    @Test
    public void canCreateDynamicFieldsInsideMapJsIndex() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            CreateFieldInsideMapJavaScript index = new CreateFieldInsideMapJavaScript();
            index.execute(store);

            try (IDocumentSession s = store.openSession()) {
                Item item = new Item();
                item.setAttributes(Arrays.asList(
                        new Attribute("T1", 10.99),
                        new Attribute("T2", 12.99),
                        new Attribute("T3", 13.99)));
                s.store(item);

                Item item2 = new Item();
                item2.setAttributes(Collections.singletonList(new Attribute("T1", 11.99)));
                s.store(item2);

                s.saveChanges();
            }

            try (IDocumentSession s = store.openSession()) {
                List<Item> items = s.advanced().documentQuery(Item.class, CreateFieldInsideMapJavaScript.class)
                        .waitForNonStaleResults()
                        .orderByDescending("T1")
                        .toList();

                assertThat(items)
                        .hasSize(2);

                assertTerm(store, index.getIndexName(), "T1", "10.99", "11.99");
                assertTerm(store, index.getIndexName(), "T2", "12.99");
                assertTerm(store, index.getIndexName(), "T3", "13.99");
            }
        }
    }

    @Test
    public void canCreateDynamicFieldFromArray() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                Item item = new Item();
                item.setId("Maciej");
                session.store(item);
                session.saveChanges();
            }

            CreateFieldInsideArrayJavaScript index = new CreateFieldInsideArrayJavaScript();
            index.execute(store);

            waitForIndexing(store);

            assertTerm(store, index.getIndexName(), "name", "john");
        }
    }

    private static void assertTerm(IDocumentStore store, String index, String fieldName, String... termsThatShouldBeStored) {
        String[] terms = store.maintenance().send(new GetTermsOperation(index, fieldName, null, 1024));

        assertThat(terms)
                .hasSize(termsThatShouldBeStored.length)
                .contains(termsThatShouldBeStored);
    }

    public static class CreateFieldInsideArrayJavaScript extends AbstractJavaScriptIndexCreationTask {
        public CreateFieldInsideArrayJavaScript() {
            setMaps(Sets.newHashSet("map('Items', function (p) {\n" +
                    "    return {\n" +
                    "        _: [ createField('name', 'john', { indexing: 'Exact', storage: false, termVector: null }) ]\n" +
                    "    };\n" +
                    "})"));
        }
    }

    public static class CreateFieldInsideMapJavaScript extends AbstractJavaScriptIndexCreationTask {
        public CreateFieldInsideMapJavaScript() {
            setMaps(Sets.newHashSet("map('Items', function (p) {\n" +
                    "    return {\n" +
                    "        _: p.attributes.map(x => createField(x.name, x.value, { indexing: 'Exact', storage: true, termVector: null }))\n" +
                    "    };\n" +
                    "})"));
        }
    }

    public static class Item {
        private String id;
        private List<Attribute> attributes;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public List<Attribute> getAttributes() {
            return attributes;
        }

        public void setAttributes(List<Attribute> attributes) {
            this.attributes = attributes;
        }
    }

    public static class Attribute {
        private String name;
        private double value;

        public Attribute() {
        }

        public Attribute(String name, double value) {
            this.name = name;
            this.value = value;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public double getValue() {
            return value;
        }

        public void setValue(double value) {
            this.value = value;
        }
    }
}
