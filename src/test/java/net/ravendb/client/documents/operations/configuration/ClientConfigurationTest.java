package net.ravendb.client.documents.operations.configuration;

import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.http.LoadBalanceBehavior;
import net.ravendb.client.http.NodeSelector;
import net.ravendb.client.http.ReadBalanceBehavior;
import net.ravendb.client.http.RequestExecutor;
import net.ravendb.client.infrastructure.DisabledOnPullRequest;
import net.ravendb.client.serverwide.operations.configuration.GetServerWideClientConfigurationOperation;
import net.ravendb.client.serverwide.operations.configuration.PutServerWideClientConfigurationOperation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Field;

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
            configurationToSave.setDisabled(true);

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
                    .isTrue();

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
            try (IDocumentSession session = store.openSession()) {
                session.load(ObjectNode.class, "users/1");
            }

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
