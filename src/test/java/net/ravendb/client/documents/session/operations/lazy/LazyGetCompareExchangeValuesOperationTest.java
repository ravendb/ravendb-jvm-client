package net.ravendb.client.documents.session.operations.lazy;

import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.documents.commands.multiGet.GetRequest;
import net.ravendb.client.documents.session.ClusterTransactionOperationsBase;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.documents.session.SessionOptions;
import net.ravendb.client.documents.session.TransactionMode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Node port of LazyCompareExchangeStartsWithTest. Unit-level: the store is never contacted,
 * opening a session and building the lazy request is purely client side.
 */
public class LazyGetCompareExchangeValuesOperationTest {

    private static GetRequest createRequest(String startsWith) {
        try (DocumentStore store = new DocumentStore("http://127.0.0.1:1", "db")) {
            store.initialize();

            SessionOptions sessionOptions = new SessionOptions();
            sessionOptions.setTransactionMode(TransactionMode.CLUSTER_WIDE);

            try (IDocumentSession session = store.openSession(sessionOptions)) {
                ClusterTransactionOperationsBase clusterSession =
                        (ClusterTransactionOperationsBase) session.advanced().clusterTransaction();

                LazyGetCompareExchangeValuesOperation<Object> op = new LazyGetCompareExchangeValuesOperation<>(
                        clusterSession, Object.class, store.getConventions(), startsWith, 0, 25);

                return op.createRequest();
            }
        }
    }

    @Test
    public void shouldIncludeStartsWithParameterWhenItHasAValue() {
        GetRequest request = createRequest("prefix/");

        assertThat(request)
                .isNotNull();
        assertThat(request.getQuery())
                .contains("startsWith=")
                .contains("prefix");
    }

    @Test
    public void shouldNotIncludeStartsWithParameterWhenItIsEmpty() {
        GetRequest request = createRequest("");

        assertThat(request)
                .isNotNull();
        assertThat(request.getQuery())
                .doesNotContain("startsWith=");
    }
}
