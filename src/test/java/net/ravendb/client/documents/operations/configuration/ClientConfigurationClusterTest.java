package net.ravendb.client.documents.operations.configuration;

import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.ClusterTestBase;
import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.http.NodeSelector;
import net.ravendb.client.http.ReadBalanceBehavior;
import net.ravendb.client.http.RequestExecutor;
import net.ravendb.client.infrastructure.DisabledOnPullRequest;
import net.ravendb.client.serverwide.operations.configuration.PutServerWideClientConfigurationOperation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

@DisabledOnPullRequest
public class ClientConfigurationClusterTest extends ClusterTestBase {

    private static final int NUMBER_OF_NODES = 3;

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    public void shouldSwitchToTestPhase_OnClientConfigurationChange_WithReadBalanceBehavior_FastestNode(boolean isServerWide) throws Exception {
        try (ClusterController cluster = createRaftCluster(NUMBER_OF_NODES)) {
            String database = getDatabaseName();
            String leaderUrl = cluster.getInitialLeader().getUrl();
            cluster.createDatabase(database, NUMBER_OF_NODES, leaderUrl);

            try (DocumentStore store = new DocumentStore(leaderUrl, database)) {
                store.getConventions().setReadBalanceBehavior(ReadBalanceBehavior.NONE);
                store.initialize();

                RequestExecutor requestExecutor = store.getRequestExecutor();

                // we are not in speed test phase and read balance behavior is not fastest node
                assertThat(waitForReadBalanceBehavior(store, requestExecutor, ReadBalanceBehavior.NONE))
                        .as("ReadBalanceBehavior should not be FastestNode, but it is")
                        .isTrue();
                assertThat(requestExecutor.getTopology().getNodes()).hasSize(NUMBER_OF_NODES);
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

                putClientConfiguration(store, disabledConfiguration(), isServerWide);

                // now we should not be in speed test phase and read balance behavior should be none
                assertThat(waitForReadBalanceBehavior(store, requestExecutor, ReadBalanceBehavior.NONE))
                        .as("ReadBalanceBehavior should not be FastestNode, but it is")
                        .isTrue();
                assertThat(getNodeSelector(requestExecutor).inSpeedTestPhase()).isFalse();
                assertThat(hasUpdateFastestNodeTimer(requestExecutor)).isFalse();
            }
        }
    }

    @Test
    public void changeClientConfiguration_ShouldUpdateTheClient() throws Exception {
        try (ClusterController cluster = createRaftCluster(NUMBER_OF_NODES)) {
            String database = getDatabaseName();
            String leaderUrl = cluster.getInitialLeader().getUrl();
            cluster.createDatabase(database, NUMBER_OF_NODES, leaderUrl);

            try (DocumentStore store = new DocumentStore(leaderUrl, database)) {
                store.getConventions().setReadBalanceBehavior(ReadBalanceBehavior.ROUND_ROBIN);
                store.getConventions().setMaxNumberOfRequestsPerSession(99);
                store.initialize();

                RequestExecutor requestExecutor = store.getRequestExecutor();
                int origin = requestExecutor.getConventions().getMaxNumberOfRequestsPerSession();

                putClientConfiguration(store, roundRobinConfiguration(100), false);
                assertWaitForClientConfiguration(store, requestExecutor, 100);

                putClientConfiguration(store, disabledConfiguration(), false);
                assertWaitForClientConfiguration(store, requestExecutor, origin);

                putClientConfiguration(store, roundRobinConfiguration(101), false);
                putClientConfiguration(store, roundRobinConfiguration(102), true);
                assertWaitForClientConfiguration(store, requestExecutor, 101);

                putClientConfiguration(store, disabledConfiguration(), false);
                assertWaitForClientConfiguration(store, requestExecutor, 102);

                putClientConfiguration(store, roundRobinConfiguration(103), false);
                assertWaitForClientConfiguration(store, requestExecutor, 103);

                putClientConfiguration(store, disabledConfiguration(), false);
                assertWaitForClientConfiguration(store, requestExecutor, 102);

                putClientConfiguration(store, disabledConfiguration(), true);
                assertWaitForClientConfiguration(store, requestExecutor, origin);
            }
        }
    }

    private static void assertWaitForClientConfiguration(IDocumentStore store, RequestExecutor requestExecutor, int maxNumberOfRequestsPerSession) throws InterruptedException {
        waitForValue(() -> {
            loadUser(store);
            return requestExecutor.getConventions().getMaxNumberOfRequestsPerSession();
        }, maxNumberOfRequestsPerSession);

        assertThat(requestExecutor.getConventions().getMaxNumberOfRequestsPerSession())
                .isEqualTo(maxNumberOfRequestsPerSession);
    }

    private static ClientConfiguration roundRobinConfiguration(int maxNumberOfRequestsPerSession) {
        ClientConfiguration configuration = new ClientConfiguration();
        configuration.setReadBalanceBehavior(ReadBalanceBehavior.ROUND_ROBIN);
        configuration.setMaxNumberOfRequestsPerSession(maxNumberOfRequestsPerSession);
        configuration.setDisabled(false);
        return configuration;
    }

    private static ClientConfiguration disabledConfiguration() {
        ClientConfiguration configuration = new ClientConfiguration();
        configuration.setDisabled(true);
        return configuration;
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

    private static void loadUser(IDocumentStore store) {
        try (IDocumentSession session = store.openSession()) {
            session.load(ObjectNode.class, "users/1");
        }
    }
}
