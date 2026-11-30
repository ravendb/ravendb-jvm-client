package net.ravendb.client.test.client.sharding;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.operations.GetDetailedStatisticsOperation;
import net.ravendb.client.documents.operations.GetStatisticsOperation;
import net.ravendb.client.infrastructure.DisabledOnPullRequest;
import net.ravendb.client.infrastructure.EnableOnServer;
import net.ravendb.client.serverwide.DatabaseRecord;
import net.ravendb.client.serverwide.DatabaseTopology;
import net.ravendb.client.serverwide.sharding.ShardingConfiguration;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Partial Node port of GetStatisticsOperationTests (sharded). The Node cases that target a node/shard
 * (maintenance.forNode / maintenance.forShard) cannot be ported: Java's MaintenanceOperationExecutor has neither.
 */
@EnableOnServer(thresholdVersion = "6.2")
@DisabledOnPullRequest
public class GetStatisticsOperationShardedTest extends RemoteTestBase {

    private IDocumentStore getShardedDocumentStore() throws Exception {
        Consumer<DatabaseRecord> customize = record -> {
            ShardingConfiguration sharding = new ShardingConfiguration();
            Map<Integer, DatabaseTopology> shards = new HashMap<>();
            for (int i = 0; i < 3; i++) {
                shards.put(i, new DatabaseTopology());
            }
            sharding.setShards(shards);
            record.setSharding(sharding);
        };
        return getDocumentStore("test_db", false, null, customize);
    }

    @Test
    public void getStatistics_ShouldThrowWithoutNodeTag() throws Exception {
        try (IDocumentStore store = getShardedDocumentStore()) {
            assertThatThrownBy(() -> store.maintenance().send(new GetStatisticsOperation()))
                    .hasMessageContaining("Query string nodeTag is mandatory, but wasn't specified");

            assertThatThrownBy(() -> store.maintenance().send(new GetDetailedStatisticsOperation()))
                    .hasMessageContaining("Query string nodeTag is mandatory, but wasn't specified");
        }
    }
}
