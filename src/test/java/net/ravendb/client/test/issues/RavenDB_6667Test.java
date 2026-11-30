package net.ravendb.client.test.issues;

import com.google.common.collect.Sets;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.AbstractJavaScriptIndexCreationTask;
import net.ravendb.client.documents.session.IDocumentSession;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_6667Test extends RemoteTestBase {

    @Test
    public void canQueryWithContainsOnIList() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            new Authors_ByNameAndBooks().execute(store);

            try (IDocumentSession session = store.openSession()) {
                Book book1 = new Book();
                book1.setName("The Witcher");
                session.store(book1);

                Book book2 = new Book();
                book2.setName("Narrenturm");
                session.store(book2);

                Book book3 = new Book();
                book3.setName("Games of thrones");
                session.store(book3);

                Author author1 = new Author();
                author1.setName("Andrzej Sapkowski");
                author1.setBookIds(Arrays.asList(book1.getId(), book2.getId()));
                session.store(author1);

                Author author2 = new Author();
                author2.setName("George R. R. Martin");
                author2.setBookIds(Collections.singletonList(book3.getId()));
                session.store(author2);

                session.saveChanges();
            }

            waitForIndexing(store);

            try (IDocumentSession session = store.openSession()) {
                List<Author> results = session.query(Authors_ByNameAndBooksResult.class, Authors_ByNameAndBooks.class)
                        .whereEquals("name", "Andrzej Sapkowski")
                        .ofType(Author.class)
                        .toList();

                assertThat(results)
                        .hasSize(1);
            }

            try (IDocumentSession session = store.openSession()) {
                List<Author> results = session.query(Authors_ByNameAndBooksResult.class, Authors_ByNameAndBooks.class)
                        .whereEquals("name", "Andrzej Sapkowski")
                        .orElse()
                        .whereEquals("books", "The Witcher")
                        .ofType(Author.class)
                        .toList();

                assertThat(results)
                        .hasSize(1);
            }
        }
    }

    public static class Authors_ByNameAndBooks extends AbstractJavaScriptIndexCreationTask {
        public Authors_ByNameAndBooks() {
            setMaps(Sets.newHashSet("map('Authors', function (author) {\n" +
                    "    return {\n" +
                    "        name: author.name,\n" +
                    "        books: author.bookIds.map(x => load(x, 'Books').name)\n" +
                    "    };\n" +
                    "})"));
        }
    }

    public static class Authors_ByNameAndBooksResult {
        private String name;
        private List<String> books;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public List<String> getBooks() {
            return books;
        }

        public void setBooks(List<String> books) {
            this.books = books;
        }
    }

    public static class Book {
        private String id;
        private String name;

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
    }

    public static class Author {
        private String id;
        private String name;
        private List<String> bookIds;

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

        public List<String> getBookIds() {
            return bookIds;
        }

        public void setBookIds(List<String> bookIds) {
            this.bookIds = bookIds;
        }
    }
}
