package net.ravendb.client.test.issues;

import net.ravendb.client.Constants;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.documents.commands.multiGet.GetRequest;
import net.ravendb.client.documents.commands.multiGet.MultiGetCommand;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.http.HttpCompressionAlgorithm;
import net.ravendb.client.http.RequestExecutor;
import net.ravendb.client.infrastructure.entities.Company;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.core5.http.Header;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_19852Test extends RemoteTestBase {

    private final List<String> multiGetEncodings = new CopyOnWriteArrayList<>();
    private HttpCompressionAlgorithm compressionAlgorithm;

    @BeforeEach
    public void captureMultiGetEncoding() {
        RequestExecutor.clearHttpClientsPool();

        // the http client decompresses the response before the command can see it, so read the header here
        RequestExecutor.configureHttpClient = builder -> builder.addResponseInterceptorFirst((response, entityDetails, context) -> {
            if (((HttpClientContext) context).getRequest().getRequestUri().endsWith("/multi_get")) {
                Header contentEncoding = response.getFirstHeader(Constants.Headers.CONTENT_ENCODING);
                multiGetEncodings.add(contentEncoding != null ? contentEncoding.getValue() : "none");
            }
        });
    }

    @AfterEach
    public void stopCapturing() {
        RequestExecutor.configureHttpClient = null;
        RequestExecutor.clearHttpClientsPool();
    }

    @Override
    protected void customizeStore(DocumentStore store) {
        if (compressionAlgorithm != null) {
            store.getConventions().setHttpCompressionAlgorithm(compressionAlgorithm);
        }
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(HttpCompressionAlgorithm.class)
    public void responseFromMultiGetIsCompressed(HttpCompressionAlgorithm algorithm) throws Exception {
        compressionAlgorithm = algorithm;

        try (DocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                Company company = new Company();
                company.setName("aaaaaaaaaa");
                session.store(company, "doc/1");
                session.saveChanges();
            }

            GetRequest request = new GetRequest();
            request.setUrl("/docs");
            request.setQuery("?id=doc/1");

            try (MultiGetCommand command = new MultiGetCommand(store.getRequestExecutor(), Collections.singletonList(request))) {
                store.getRequestExecutor().execute(command);

                assertThat(command.getResult())
                        .hasSize(1);
                assertThat(command.getResult().get(0).getResult())
                        .contains("aaaaaaaaaa");
            }

            // null checks the default algorithm
            assertThat(multiGetEncodings)
                    .containsExactly(HttpCompressionAlgorithm.getContentEncoding(store.getConventions().getHttpCompressionAlgorithm()));
        }
    }
}
