package net.ravendb.client.test.issues;

import net.ravendb.client.ClusterTestBase;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.exceptions.RavenException;
import net.ravendb.client.exceptions.documents.bulkinsert.BulkInsertAbortedException;
import net.ravendb.client.infrastructure.DisabledOnPullRequest;
import net.ravendb.client.serverwide.DatabaseRecord;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisabledOnPullRequest
public class RavenDB_4563Test extends ClusterTestBase {

    @Test
    public void bulk_insert_throws_when_server_is_down() throws Exception {
        try (ClusterController cluster = createRaftCluster(1)) {
            ClusterNode node = cluster.getInitialLeader();
            String databaseName = getDatabaseName();
            cluster.createDatabase(new DatabaseRecord(databaseName), 1, node.getUrl());

            try (DocumentStore store = new DocumentStore(node.getUrl(), databaseName)) {
                store.initialize();

                Exception exp = null;
                for (int run = 0; run < 5; run++) {
                    try {
                        try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                            if (run == 0) {
                                continue;
                            }

                            for (int j = 0; j < 10000; j++) {
                                bulkInsert.store(new Sample());

                                if (j == 5000 && run == 2) {
                                    cluster.disposeServer(node.getNodeTag());
                                    Thread.sleep(100);
                                }
                            }
                        }
                    } catch (Exception e) {
                        exp = e;
                    } finally {
                        switch (run) {
                            case 0:
                            case 1:
                                assertThat(exp)
                                        .isNull();
                                break;
                            case 2:
                                assertThat(exp)
                                        .isExactlyInstanceOf(BulkInsertAbortedException.class);
                                break;
                            case 3:
                            case 4:
                                assertThat(exp)
                                        .isExactlyInstanceOf(RavenException.class);
                                break;
                            default:
                                throw new IllegalArgumentException();
                        }
                    }
                }
            }
        }
    }

    public static class Sample {
        private String id;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }
    }
}
