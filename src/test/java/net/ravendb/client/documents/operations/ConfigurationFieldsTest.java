package net.ravendb.client.documents.operations;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.indexes.AbstractJavaScriptIndexCreationTask;
import net.ravendb.client.documents.indexes.IndexStats;
import net.ravendb.client.documents.operations.backups.BackupType;
import net.ravendb.client.documents.operations.backups.PeriodicBackupConfiguration;
import net.ravendb.client.documents.operations.backups.S3Settings;
import net.ravendb.client.documents.operations.backups.S3StorageClass;
import net.ravendb.client.documents.operations.backups.UpdatePeriodicBackupOperation;
import net.ravendb.client.documents.operations.connectionStrings.PutConnectionStringOperation;
import net.ravendb.client.documents.operations.etl.AddEtlOperation;
import net.ravendb.client.documents.operations.etl.RavenConnectionString;
import net.ravendb.client.documents.operations.etl.RavenEtlConfiguration;
import net.ravendb.client.documents.operations.etl.Transformation;
import net.ravendb.client.documents.operations.indexes.GetIndexStatisticsOperation;
import net.ravendb.client.documents.operations.indexes.GetIndexesStatisticsOperation;
import net.ravendb.client.documents.operations.indexes.StartIndexingOperation;
import net.ravendb.client.documents.operations.indexes.StopIndexingOperation;
import net.ravendb.client.documents.operations.ongoingTasks.OngoingTaskBackup;
import net.ravendb.client.documents.operations.ongoingTasks.OngoingTaskType;
import net.ravendb.client.documents.operations.replication.ExternalReplication;
import net.ravendb.client.documents.operations.replication.UpdateExternalReplicationOperation;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.infrastructure.DisabledOnPullRequest;
import net.ravendb.client.infrastructure.EnableOnServer;
import net.ravendb.client.infrastructure.entities.User;
import net.ravendb.client.serverwide.DatabaseRecordWithEtag;
import net.ravendb.client.serverwide.operations.GetDatabaseRecordOperation;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

public class ConfigurationFieldsTest extends RemoteTestBase {

    private static DatabaseRecordWithEtag getDatabaseRecord(IDocumentStore store) {
        return store.maintenance().server().send(new GetDatabaseRecordOperation(store.getDatabase()));
    }

    private static String[] staleIndexNames(DatabaseStatistics statistics) {
        return Arrays.stream(statistics.getStaleIndexes())
                .map(IndexInformation::getName)
                .toArray(String[]::new);
    }

    @Test
    public void returnsStaleIndexNamesInStatistics() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Users_ByName index = new Users_ByName();
            store.maintenance().send(new StopIndexingOperation());
            index.execute(store);

            try (IDocumentSession session = store.openSession()) {
                User user = new User();
                user.setName("John");
                session.store(user);
                session.saveChanges();
            }

            assertThat(staleIndexNames(store.maintenance().send(new GetStatisticsOperation())))
                    .containsExactly(index.getIndexName());
            assertThat(staleIndexNames(store.maintenance().send(new GetDetailedStatisticsOperation())))
                    .containsExactly(index.getIndexName());

            store.maintenance().send(new StartIndexingOperation());
            waitForIndexing(store);

            assertThat(staleIndexNames(store.maintenance().send(new GetStatisticsOperation())))
                    .isEmpty();
        }
    }

    @Test
    public void returnsCollectionStatsKeyedByTheServerCollectionNameInIndexStatistics() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Users_ByName index = new Users_ByName();
            index.execute(store);

            try (IDocumentSession session = store.openSession()) {
                User user = new User();
                user.setName("John");
                session.store(user);
                session.saveChanges();
            }
            waitForIndexing(store);

            IndexStats stats = store.maintenance().send(new GetIndexStatisticsOperation(index.getIndexName()));
            IndexStats[] allStats = store.maintenance().send(new GetIndexesStatisticsOperation());

            for (IndexStats indexStats : Arrays.asList(stats, allStats[0])) {
                assertThat(indexStats.getCollections().keySet())
                        .containsExactly("Users");

                IndexStats.CollectionStats collectionStats = indexStats.getCollections().get("Users");
                assertThat(collectionStats.getLastProcessedDocumentEtag())
                        .isGreaterThan(0);
                assertThat(collectionStats.getLastProcessedTimeSeriesDeletedRangeEtag())
                        .isZero();
            }
        }
    }

    @Test
    @EnableOnServer(thresholdVersion = "7.2")
    public void returnsCountOfRemoteAttachmentsInDetailedStatistics() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            DetailedDatabaseStatistics stats = store.maintenance().send(new GetDetailedStatisticsOperation());

            assertThat(stats.getCountOfRemoteAttachments())
                    .isZero();
        }
    }

    @Test
    @DisabledOnPullRequest
    public void storesPinToMentorNodeAndMaxReadOpsPerSecondOfAPeriodicBackup() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            // the task is disabled, so the (fake) S3 destination is never contacted
            S3Settings s3Settings = new S3Settings();
            s3Settings.setDisabled(true);
            s3Settings.setBucketName("bucket");
            s3Settings.setStorageClass(S3StorageClass.GLACIER_INSTANT_RETRIEVAL);

            PeriodicBackupConfiguration backupConfiguration = new PeriodicBackupConfiguration();
            backupConfiguration.setName("myBackup");
            backupConfiguration.setDisabled(true);
            backupConfiguration.setBackupType(BackupType.BACKUP);
            backupConfiguration.setFullBackupFrequency("0 0 1 1 *");
            backupConfiguration.setPinToMentorNode(true);
            backupConfiguration.setMaxReadOpsPerSecond(100);
            backupConfiguration.setS3Settings(s3Settings);

            store.maintenance().send(new UpdatePeriodicBackupOperation(backupConfiguration));

            PeriodicBackupConfiguration backup = getDatabaseRecord(store).getPeriodicBackups().get(0);
            assertThat(backup.isPinToMentorNode())
                    .isTrue();
            assertThat(backup.getMaxReadOpsPerSecond())
                    .isEqualTo(100);
            assertThat(backup.getS3Settings().getStorageClass())
                    .isEqualTo(S3StorageClass.GLACIER_INSTANT_RETRIEVAL);

            OngoingTaskBackup task = (OngoingTaskBackup) store.maintenance()
                    .send(new GetOngoingTaskInfoOperation("myBackup", OngoingTaskType.BACKUP));
            assertThat(task.isPinToMentorNode())
                    .isTrue();
        }
    }

    @Test
    @DisabledOnPullRequest
    public void storesPinToMentorNodeOfAnExternalReplicationAndARavenEtl() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            RavenConnectionString connectionString = new RavenConnectionString();
            connectionString.setName("cs");
            connectionString.setDatabase("target");
            connectionString.setTopologyDiscoveryUrls(store.getUrls());
            store.maintenance().send(new PutConnectionStringOperation<>(connectionString));

            ExternalReplication externalReplication = new ExternalReplication("target", "cs");
            externalReplication.setName("replication");
            externalReplication.setDisabled(true);
            externalReplication.setPinToMentorNode(true);
            store.maintenance().send(new UpdateExternalReplicationOperation(externalReplication));

            Transformation transformation = new Transformation();
            transformation.setName("script");
            transformation.setCollections(Collections.singletonList("Users"));

            RavenEtlConfiguration etlConfiguration = new RavenEtlConfiguration();
            etlConfiguration.setName("etl");
            etlConfiguration.setConnectionStringName("cs");
            etlConfiguration.setDisabled(true);
            etlConfiguration.setPinToMentorNode(true);
            etlConfiguration.setTransforms(Collections.singletonList(transformation));
            store.maintenance().send(new AddEtlOperation<>(etlConfiguration));

            DatabaseRecordWithEtag record = getDatabaseRecord(store);
            assertThat(record.getExternalReplications().get(0).isPinToMentorNode())
                    .isTrue();
            assertThat(record.getRavenEtls().get(0).isPinToMentorNode())
                    .isTrue();
        }
    }

    public static class Users_ByName extends AbstractJavaScriptIndexCreationTask {
        public Users_ByName() {
            setMaps(Collections.singleton("map('Users', u => ({ name: u.name }))"));
        }
    }
}
