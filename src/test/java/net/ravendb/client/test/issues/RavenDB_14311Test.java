package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.infrastructure.EnableOnServer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class RavenDB_14311Test extends RemoteTestBase {

    // the parser fix (readable syntax error instead of NullReferenceException) landed in RavenDB 7.2
    @Test
    @EnableOnServer(thresholdVersion = "7.2")
    public void invalidQueryWithExtraParenthesesShouldThrowSyntaxErrorNotNre() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                // note the extra '()' after search(...) - this is invalid RQL syntax
                assertThatThrownBy(() -> session.advanced()
                        .rawQuery(Doc.class, "from docs where search(StrVal, \"a\")()")
                        .toList())
                        .hasMessageContaining("Expected a method name before '('")
                        .satisfies(e -> assertThat(e.getMessage()).doesNotContain("NullReferenceException"));
            }
        }
    }

    @Test
    public void validSearchQueryShouldStillWork() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                // the fix must not reject a legitimate search() call
                List<Doc> results = session.advanced()
                        .rawQuery(Doc.class, "from docs where search(StrVal, \"a\")")
                        .toList();

                assertThat(results)
                        .hasSize(0);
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
}
