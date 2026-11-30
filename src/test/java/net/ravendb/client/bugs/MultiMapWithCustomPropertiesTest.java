package net.ravendb.client.bugs;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.AbstractJavaScriptIndexCreationTask;
import net.ravendb.client.documents.indexes.IndexErrors;
import net.ravendb.client.documents.operations.indexes.GetIndexErrorsOperation;
import net.ravendb.client.documents.session.IDocumentSession;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThat;

public class MultiMapWithCustomPropertiesTest extends RemoteTestBase {

    @Test
    public void can_create_index() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                Cat cat = new Cat();
                cat.setName("Tom");
                cat.setCatsOnlyProperty("Miau");
                session.store(cat);

                Dog dog = new Dog();
                dog.setName("Oscar");
                session.store(dog);

                session.saveChanges();
            }

            new CatsAndDogs().execute(store);

            waitForIndexing(store);

            IndexErrors[] errors = store.maintenance().send(new GetIndexErrorsOperation());
            assertThat(errors[0].getErrors())
                    .hasSize(0);

            try (IDocumentSession s = store.openSession()) {
                assertThat(s.query(Cat.class, CatsAndDogs.class)
                        .whereEquals("catsOnlyProperty", "Miau")
                        .toList())
                        .hasSize(1);

                assertThat(s.query(Dog.class, CatsAndDogs.class)
                        .whereEquals("name", "Oscar")
                        .toList())
                        .hasSize(1);
            }
        }
    }

    public static class CatsAndDogs extends AbstractJavaScriptIndexCreationTask {
        public CatsAndDogs() {
            setMaps(new HashSet<>(Arrays.asList(
                    "map('Cats', c => ({ name: c.name, catsOnlyProperty: c.catsOnlyProperty }))",
                    "map('Dogs', d => ({ name: d.name, catsOnlyProperty: null }))"
            )));
        }
    }

    public static class Cat {
        private String name;
        private String catsOnlyProperty;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getCatsOnlyProperty() {
            return catsOnlyProperty;
        }

        public void setCatsOnlyProperty(String catsOnlyProperty) {
            this.catsOnlyProperty = catsOnlyProperty;
        }
    }

    public static class Dog {
        private String name;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }
}
