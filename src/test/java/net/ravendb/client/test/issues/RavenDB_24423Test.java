package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.documents.session.OrderingType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_24423Test extends RemoteTestBase {

    @Test
    public void canSortBengaliAlphabetByOrderByAlphaNumeric() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                Dto dto1 = new Dto();
                dto1.setTitle("বাংলাবর্ণমালাবালিলিপি");
                session.store(dto1);

                Dto dto2 = new Dto();
                dto2.setTitle("বাংলাবর্ণমালা1");
                session.store(dto2);

                session.saveChanges();
            }

            try (IDocumentSession session = store.openSession()) {
                List<Dto> results = session.advanced().documentQuery(Dto.class)
                        .waitForNonStaleResults()
                        .orderBy("title", OrderingType.ALPHA_NUMERIC)
                        .toList();

                assertThat(results)
                        .isNotNull()
                        .hasSize(2);
            }
        }
    }

    public static class Dto {
        private String id;
        private String title;
        private int intValue;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public int getIntValue() {
            return intValue;
        }

        public void setIntValue(int intValue) {
            this.intValue = intValue;
        }
    }
}
