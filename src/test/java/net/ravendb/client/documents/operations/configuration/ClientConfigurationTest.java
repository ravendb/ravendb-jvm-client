package net.ravendb.client.documents.operations.configuration;

import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.http.LoadBalanceBehavior;
import net.ravendb.client.http.NodeSelector;
import net.ravendb.client.http.ReadBalanceBehavior;
import net.ravendb.client.http.RequestExecutor;
import net.ravendb.client.http.Topology;
import net.ravendb.client.infrastructure.DisabledOnPullRequest;
import net.ravendb.client.serverwide.DatabaseRecordWithEtag;
import net.ravendb.client.serverwide.commands.GetDatabaseTopologyCommand;
import net.ravendb.client.serverwide.operations.GetDatabaseRecordOperation;
import net.ravendb.client.serverwide.operations.ReorderDatabaseMembersOperation;
import net.ravendb.client.serverwide.operations.UpdateDatabaseOperation;
import net.ravendb.client.serverwide.operations.configuration.GetServerWideClientConfigurationOperation;
import net.ravendb.client.serverwide.operations.configuration.PutServerWideClientConfigurationOperation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

@DisabledOnPullRequest
public class ClientConfigurationTest extends RemoteTestBase {

    @Test
    public void canSaveAndReadServerWideClientConfiguration() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {

            ClientConfiguration configurationToSave = new ClientConfiguration();
            configurationToSave.setMaxNumberOfRequestsPerSession(80);
            configurationToSave.setReadBalanceBehavior(ReadBalanceBehavior.FASTEST_NODE);
            configurationToSave.setDisabled(true);
            configurationToSave.setLoadBalanceBehavior(LoadBalanceBehavior.NONE);
            configurationToSave.setLoadBalancerContextSeed(0);

            PutServerWideClientConfigurationOperation saveOperation = new PutServerWideClientConfigurationOperation(configurationToSave);

            store.maintenance().server().send(saveOperation);

            GetServerWideClientConfigurationOperation operation = new GetServerWideClientConfigurationOperation();
            ClientConfiguration newConfiguration = store.maintenance().server().send(operation);

            assertThat(newConfiguration)
                    .isNotNull();

            assertThat(newConfiguration.isDisabled())
                    .isTrue();

            assertThat(newConfiguration.getMaxNumberOfRequestsPerSession())
                    .isEqualTo(80);

            assertThat(newConfiguration.getLoadBalancerContextSeed())
                    .isEqualTo(0);

            assertThat(newConfiguration.getLoadBalanceBehavior())
                    .isEqualTo(LoadBalanceBehavior.NONE);

            assertThat(newConfiguration.getReadBalanceBehavior())
                    .isEqualTo(ReadBalanceBehavior.FASTEST_NODE);
        }
    }

    @Test
    public void canHandleNoConfiguration() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            GetClientConfigurationOperation operation = new GetClientConfigurationOperation();
            GetClientConfigurationOperation.Result result = store.maintenance().send(operation);

            assertThat(result.getEtag())
                    .isNotNull();
        }
    }

    @Test
    public void canSaveAndReadClientConfiguration() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {

            ClientConfiguration configurationToSave = new ClientConfiguration();
            configurationToSave.setEtag(123L);
            configurationToSave.setMaxNumberOfRequestsPerSession(80);
            configurationToSave.setReadBalanceBehavior(ReadBalanceBehavior.FASTEST_NODE);
            configurationToSave.setDisabled(false); // a disabled database configuration would be replaced by any server-wide one left by other tests

            PutClientConfigurationOperation saveOperation = new PutClientConfigurationOperation(configurationToSave);

            store.maintenance().send(saveOperation);

            GetClientConfigurationOperation operation = new GetClientConfigurationOperation();
            GetClientConfigurationOperation.Result result = store.maintenance().send(operation);

            assertThat(result.getEtag())
                    .isNotNull();

            ClientConfiguration newConfiguration = result.getConfiguration();

            assertThat(newConfiguration)
                    .isNotNull();

            assertThat(newConfiguration.isDisabled())
                    .isFalse();

            assertThat(newConfiguration.getMaxNumberOfRequestsPerSession())
                    .isEqualTo(80);

            assertThat(newConfiguration.getReadBalanceBehavior())
                    .isEqualTo(ReadBalanceBehavior.FASTEST_NODE);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void shouldSwitchToTestPhase_OnClientConfigurationChange_WithReadBalanceBehavior_FastestNode(boolean isServerWide) throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            RequestExecutor requestExecutor = store.getRequestExecutor();

            try {
                // we are not in speed test phase and read balance behavior is not fastest node
                assertThat(waitForReadBalanceBehavior(store, requestExecutor, ReadBalanceBehavior.NONE))
                        .as("ReadBalanceBehavior should not be FastestNode, but it is")
                        .isTrue();
                assertThat(getNodeSelector(requestExecutor).inSpeedTestPhase()).isFalse();
                assertThat(hasUpdateFastestNodeTimer(requestExecutor)).isFalse();

                ClientConfiguration configuration = new ClientConfiguration();
                configuration.setReadBalanceBehavior(ReadBalanceBehavior.FASTEST_NODE);
                configuration.setDisabled(false);
                putClientConfiguration(store, configuration, isServerWide);

                // now we should be in speed test phase and read balance behavior should be fastest node
                assertThat(waitForReadBalanceBehavior(store, requestExecutor, ReadBalanceBehavior.FASTEST_NODE))
                        .as("ReadBalanceBehavior should be FastestNode, but it is not")
                        .isTrue();
                assertThat(getNodeSelector(requestExecutor).inSpeedTestPhase()).isTrue();
                assertThat(hasUpdateFastestNodeTimer(requestExecutor)).isTrue();

                ClientConfiguration disabledConfiguration = new ClientConfiguration();
                disabledConfiguration.setDisabled(true);
                putClientConfiguration(store, disabledConfiguration, isServerWide);

                // now we should not be in speed test phase and read balance behavior should be none
                assertThat(waitForReadBalanceBehavior(store, requestExecutor, ReadBalanceBehavior.NONE))
                        .as("ReadBalanceBehavior should not be FastestNode, but it is")
                        .isTrue();
                assertThat(getNodeSelector(requestExecutor).inSpeedTestPhase()).isFalse();
                assertThat(hasUpdateFastestNodeTimer(requestExecutor)).isFalse();
            } finally {
                ClientConfiguration disabledConfiguration = new ClientConfiguration();
                disabledConfiguration.setDisabled(true);
                putClientConfiguration(store, disabledConfiguration, isServerWide);
            }
        }
    }

    @Test
    public void canSetClientConfigurationOnDatabaseCreation() throws Exception {
        try (IDocumentStore store = getDocumentStore("test_db", false, null, r -> r.setClient(maxRequestsConfiguration(50)))) {
            RequestExecutor requestExecutor = store.getRequestExecutor();

            loadUser(store); // forcing client configuration update

            assertThat(requestExecutor.getConventions().getMaxNumberOfRequestsPerSession())
                    .isEqualTo(50);
        }
    }

    @Test
    public void canSetClientConfigurationAfterDatabaseCreation() throws Exception {
        try (IDocumentStore store = getDocumentStore("test_db", false, null, r -> r.setClient(maxRequestsConfiguration(50)))) {
            RequestExecutor requestExecutor = store.getRequestExecutor();

            loadUser(store); // forcing client configuration update

            assertThat(requestExecutor.getConventions().getMaxNumberOfRequestsPerSession())
                    .isEqualTo(50);

            DatabaseRecordWithEtag databaseRecord = store.maintenance().server().send(new GetDatabaseRecordOperation(store.getDatabase()));
            databaseRecord.setClient(null);
            store.maintenance().server().send(new UpdateDatabaseOperation(databaseRecord, databaseRecord.getEtag()));

            loadUser(store); // forcing client configuration update

            assertThat(requestExecutor.getConventions().getMaxNumberOfRequestsPerSession())
                    .isEqualTo(30);
        }
    }

    @Test
    public void changeClientConfigurationForDatabase() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            RequestExecutor requestExecutor = store.getRequestExecutor();

            ClientConfiguration configuration = new ClientConfiguration();
            configuration.setReadBalanceBehavior(ReadBalanceBehavior.NONE);
            configuration.setLoadBalanceBehavior(LoadBalanceBehavior.NONE);
            configuration.setLoadBalancerContextSeed(0);
            configuration.setDisabled(false);
            store.maintenance().send(new PutClientConfigurationOperation(configuration));

            loadUser(store); // forcing client configuration update

            configuration = new ClientConfiguration();
            configuration.setReadBalanceBehavior(ReadBalanceBehavior.ROUND_ROBIN);
            configuration.setLoadBalanceBehavior(LoadBalanceBehavior.USE_SESSION_CONTEXT);
            configuration.setLoadBalancerContextSeed(10);
            configuration.setDisabled(false);
            store.maintenance().send(new PutClientConfigurationOperation(configuration));

            loadUser(store); // forcing client configuration update

            assertThat(store.getConventions().getReadBalanceBehavior()).isEqualTo(ReadBalanceBehavior.NONE);
            assertThat(store.getConventions().getLoadBalanceBehavior()).isEqualTo(LoadBalanceBehavior.NONE);
            assertThat(store.getConventions().getLoadBalancerContextSeed()).isEqualTo(0);
            assertThat(requestExecutor.getConventions().getReadBalanceBehavior()).isEqualTo(ReadBalanceBehavior.ROUND_ROBIN);
            assertThat(requestExecutor.getConventions().getLoadBalanceBehavior()).isEqualTo(LoadBalanceBehavior.USE_SESSION_CONTEXT);
            assertThat(requestExecutor.getConventions().getLoadBalancerContextSeed()).isEqualTo(10);
        }
    }

    @Test
    public void databaseClientConfigurationHasPrecedenceOverGlobal() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try {
                RequestExecutor requestExecutor = store.getRequestExecutor();

                store.maintenance().send(new PutClientConfigurationOperation(readBalanceConfiguration(ReadBalanceBehavior.ROUND_ROBIN)));
                store.maintenance().server().send(new PutServerWideClientConfigurationOperation(readBalanceConfiguration(ReadBalanceBehavior.FASTEST_NODE)));

                loadUser(store); // forcing client configuration update

                assertThat(store.getConventions().getReadBalanceBehavior()).isEqualTo(ReadBalanceBehavior.NONE);
                assertThat(requestExecutor.getConventions().getReadBalanceBehavior()).isEqualTo(ReadBalanceBehavior.ROUND_ROBIN);
            } finally {
                disableServerWideClientConfiguration(store);
            }
        }
    }

    @Test
    public void changeClientConfiguration_ShouldUpdateTheClient() throws Exception {
        storeCustomization = s -> {
            s.getConventions().setReadBalanceBehavior(ReadBalanceBehavior.ROUND_ROBIN);
            s.getConventions().setMaxNumberOfRequestsPerSession(99);
        };

        try (IDocumentStore store = getDocumentStore()) {
            try {
                ClientConfiguration disabled = new ClientConfiguration();
                disabled.setDisabled(true);
                PutClientConfigurationOperation putDatabaseClientConfigDisabled = new PutClientConfigurationOperation(disabled);

                RequestExecutor requestExecutor = store.getRequestExecutor();
                int origin = requestExecutor.getConventions().getMaxNumberOfRequestsPerSession();

                store.maintenance().send(new PutClientConfigurationOperation(roundRobinConfiguration(100)));
                assertWaitForClientConfiguration(store, requestExecutor, 100);

                store.maintenance().send(putDatabaseClientConfigDisabled);
                assertWaitForClientConfiguration(store, requestExecutor, origin);

                store.maintenance().send(new PutClientConfigurationOperation(roundRobinConfiguration(101)));
                assertWaitForClientConfiguration(store, requestExecutor, 101);
                store.maintenance().server().send(new PutServerWideClientConfigurationOperation(roundRobinConfiguration(102)));
                assertWaitForClientConfiguration(store, requestExecutor, 101);

                store.maintenance().send(putDatabaseClientConfigDisabled);
                assertWaitForClientConfiguration(store, requestExecutor, 102);

                store.maintenance().send(new PutClientConfigurationOperation(roundRobinConfiguration(103)));
                assertWaitForClientConfiguration(store, requestExecutor, 103);

                store.maintenance().send(putDatabaseClientConfigDisabled);
                assertWaitForClientConfiguration(store, requestExecutor, 102);

                store.maintenance().server().send(new PutServerWideClientConfigurationOperation(disabled));
                assertWaitForClientConfiguration(store, requestExecutor, origin);
            } finally {
                disableServerWideClientConfiguration(store);
            }
        }
    }

    @Test
    public void changeGloballyClientConfiguration() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try {
                RequestExecutor requestExecutor = store.getRequestExecutor();
                store.maintenance().server().send(new PutServerWideClientConfigurationOperation(readBalanceConfiguration(ReadBalanceBehavior.NONE)));

                loadUser(store); // forcing client configuration update

                store.maintenance().server().send(new PutServerWideClientConfigurationOperation(readBalanceConfiguration(ReadBalanceBehavior.ROUND_ROBIN)));

                loadUser(store); // forcing client configuration update

                assertThat(store.getConventions().getReadBalanceBehavior()).isEqualTo(ReadBalanceBehavior.NONE);
                assertThat(requestExecutor.getConventions().getReadBalanceBehavior()).isEqualTo(ReadBalanceBehavior.ROUND_ROBIN);
            } finally {
                disableServerWideClientConfiguration(store);
            }
        }
    }

    @Test
    public void ravenDB_13737() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentStore testedStore = new DocumentStore(store.getUrls(), store.getDatabase()).initialize()) {
                store.maintenance().send(new PutClientConfigurationOperation(readBalanceConfiguration(ReadBalanceBehavior.ROUND_ROBIN)));
                store.maintenance().server().send(new PutServerWideClientConfigurationOperation(readBalanceConfiguration(ReadBalanceBehavior.FASTEST_NODE)));

                // the first topology update starts when the executor is created and is counted as a server request;
                // in Java it can finish after `before` is read, so wait for it to keep it out of the count
                RequestExecutor testedRequestExecutor = testedStore.getRequestExecutor();
                assertThat(waitForValue(() -> testedRequestExecutor.getTopology() != null, true))
                        .isTrue();

                try (IDocumentSession session = testedStore.openSession()) {
                    long before = session.advanced().getRequestExecutor().numberOfServerRequests.get();
                    session.load(ObjectNode.class, "users/1"); // forcing client configuration update
                    assertThat(session.advanced().getRequestExecutor().numberOfServerRequests.get() - before)
                            .isEqualTo(2);
                }

                try (IDocumentSession session = testedStore.openSession()) {
                    long before = session.advanced().getRequestExecutor().numberOfServerRequests.get();
                    session.load(ObjectNode.class, "users/1");
                    assertThat(session.advanced().getRequestExecutor().numberOfServerRequests.get() - before)
                            .isEqualTo(1);
                }
            } finally {
                disableServerWideClientConfiguration(store);
            }
        }
    }

    @Test
    public void putClientConfiguration_ShouldNotChangeTopologyEtag() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Topology initTopology = getTopology(store);

            // just increment topology etag so it will not be initial value -1
            DatabaseRecordWithEtag record = store.maintenance().server().send(new GetDatabaseRecordOperation(store.getDatabase()));
            List<String> fixedOrder = new ArrayList<>(record.getTopology().getAllNodes());
            store.maintenance().server().send(new ReorderDatabaseMembersOperation(store.getDatabase(), fixedOrder, true));

            Topology topologyBefore = getTopology(store);
            assertThat(topologyBefore.getEtag())
                    .isGreaterThan(initTopology.getEtag());

            ClientConfiguration configuration = new ClientConfiguration();
            configuration.setReadBalanceBehavior(ReadBalanceBehavior.ROUND_ROBIN);
            store.maintenance().send(new PutClientConfigurationOperation(configuration));

            Topology topologyAfter = getTopology(store);

            assertThat(topologyAfter.getEtag())
                    .isEqualTo(topologyBefore.getEtag());
        }
    }

    private Consumer<DocumentStore> storeCustomization;

    @Override
    protected void customizeStore(DocumentStore store) {
        if (storeCustomization != null) {
            storeCustomization.accept(store);
        }
    }

    private static Topology getTopology(IDocumentStore store) {
        GetDatabaseTopologyCommand command = new GetDatabaseTopologyCommand();
        store.getRequestExecutor().execute(command);
        return command.getResult();
    }

    private static void assertWaitForClientConfiguration(IDocumentStore store, RequestExecutor requestExecutor, int maxNumberOfRequestsPerSession) throws InterruptedException {
        waitForValue(() -> {
            loadUser(store);
            return requestExecutor.getConventions().getMaxNumberOfRequestsPerSession();
        }, maxNumberOfRequestsPerSession);

        assertThat(requestExecutor.getConventions().getMaxNumberOfRequestsPerSession())
                .isEqualTo(maxNumberOfRequestsPerSession);
    }

    private static void disableServerWideClientConfiguration(IDocumentStore store) {
        ClientConfiguration disabled = new ClientConfiguration();
        disabled.setDisabled(true);
        store.maintenance().server().send(new PutServerWideClientConfigurationOperation(disabled));
    }

    private static ClientConfiguration maxRequestsConfiguration(int maxNumberOfRequestsPerSession) {
        ClientConfiguration configuration = new ClientConfiguration();
        configuration.setMaxNumberOfRequestsPerSession(maxNumberOfRequestsPerSession);
        return configuration;
    }

    private static ClientConfiguration readBalanceConfiguration(ReadBalanceBehavior readBalanceBehavior) {
        ClientConfiguration configuration = new ClientConfiguration();
        configuration.setReadBalanceBehavior(readBalanceBehavior);
        configuration.setDisabled(false);
        return configuration;
    }

    private static ClientConfiguration roundRobinConfiguration(int maxNumberOfRequestsPerSession) {
        ClientConfiguration configuration = readBalanceConfiguration(ReadBalanceBehavior.ROUND_ROBIN);
        configuration.setMaxNumberOfRequestsPerSession(maxNumberOfRequestsPerSession);
        return configuration;
    }

    private static void loadUser(IDocumentStore store) {
        try (IDocumentSession session = store.openSession()) {
            session.load(ObjectNode.class, "users/1");
        }
    }

    private static void putClientConfiguration(IDocumentStore store, ClientConfiguration configuration, boolean isServerWide) {
        if (isServerWide) {
            store.maintenance().server().send(new PutServerWideClientConfigurationOperation(configuration));
        } else {
            store.maintenance().send(new PutClientConfigurationOperation(configuration));
        }
    }

    private static boolean waitForReadBalanceBehavior(IDocumentStore store, RequestExecutor requestExecutor, ReadBalanceBehavior expected) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5_000;
        while (true) {
            loadUser(store);

            if (requestExecutor.getConventions().getReadBalanceBehavior() == expected) {
                return true;
            }

            if (System.currentTimeMillis() > deadline) {
                return false;
            }

            Thread.sleep(1_000);
        }
    }

    private static NodeSelector getNodeSelector(RequestExecutor requestExecutor) throws Exception {
        Field field = RequestExecutor.class.getDeclaredField("_nodeSelector");
        field.setAccessible(true);
        return (NodeSelector) field.get(requestExecutor);
    }

    private static boolean hasUpdateFastestNodeTimer(RequestExecutor requestExecutor) throws Exception {
        Field field = NodeSelector.class.getDeclaredField("_updateFastestNodeTimer");
        field.setAccessible(true);
        return field.get(getNodeSelector(requestExecutor)) != null;
    }
}
