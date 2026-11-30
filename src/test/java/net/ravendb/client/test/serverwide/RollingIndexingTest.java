package net.ravendb.client.test.serverwide;

import net.ravendb.client.ClusterTestBase;
import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.documents.indexes.AbstractJavaScriptIndexCreationTask;
import net.ravendb.client.documents.indexes.IndexDeploymentMode;
import net.ravendb.client.documents.indexes.RollingIndexDeployment;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.infrastructure.DisabledOnPullRequest;
import net.ravendb.client.infrastructure.entities.User;
import net.ravendb.client.serverwide.DatabaseRecord;
import net.ravendb.client.serverwide.DatabaseRecordWithEtag;
import net.ravendb.client.serverwide.operations.GetDatabaseRecordOperation;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

@DisabledOnPullRequest
public class RollingIndexingTest extends ClusterTestBase {

    @Test
    public void canMapRollingIndexesTypes() throws Exception {
        try (ClusterController cluster = createRaftCluster(2)) {
            String databaseName = getDatabaseName();
            int numberOfNodes = 2;

            cluster.createDatabase(new DatabaseRecord(databaseName), numberOfNodes, cluster.getInitialLeader().getUrl());

            try (DocumentStore leaderStore = new DocumentStore(cluster.getInitialLeader().getUrl(), databaseName)) {
                leaderStore.initialize();

                try (IDocumentSession session = leaderStore.openSession()) {
                    User user = new User();
                    user.setName("John");
                    session.store(user, "users/1-A");
                    session.saveChanges();
                }

                UsersIndex index = new UsersIndex();
                index.setDeploymentMode(IndexDeploymentMode.ROLLING);

                leaderStore.executeIndexes(Collections.singletonList(index));

                waitForIndexingInTheCluster(leaderStore, leaderStore.getDatabase(), Duration.ofSeconds(10));

                DatabaseRecordWithEtag databaseRecord = leaderStore.maintenance().server()
                        .send(new GetDatabaseRecordOperation(leaderStore.getDatabase()));

                DatabaseRecord.IndexHistoryEntry indexHistory = databaseRecord.getIndexesHistory().get("UsersIndex").get(0);
                assertThat(indexHistory)
                        .isNotNull();

                assertThat(indexHistory.getRollingDeployment())
                        .isNotNull();

                RollingIndexDeployment deploymentA = indexHistory.getRollingDeployment().get("A");
                assertThat(deploymentA)
                        .isNotNull();

                assertThat(deploymentA.getStartedAt())
                        .isNotNull();
                assertThat(deploymentA.getCreatedAt())
                        .isNotNull();
                assertThat(deploymentA.getFinishedAt())
                        .isNotNull();
            }
        }
    }

    public static class UsersIndex extends AbstractJavaScriptIndexCreationTask {
        public UsersIndex() {
            setMaps(Collections.singleton("map('Users', u => ({ name: u.name }))"));
        }
    }
}
