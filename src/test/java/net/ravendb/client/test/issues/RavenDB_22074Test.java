package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.operations.dataArchival.ConfigureDataArchivalOperation;
import net.ravendb.client.documents.operations.dataArchival.DataArchivalConfiguration;
import net.ravendb.client.documents.operations.expiration.ConfigureExpirationOperation;
import net.ravendb.client.documents.operations.expiration.ExpirationConfiguration;
import net.ravendb.client.documents.operations.refresh.ConfigureRefreshOperation;
import net.ravendb.client.documents.operations.refresh.RefreshConfiguration;
import net.ravendb.client.infrastructure.DisabledOnPullRequest;
import net.ravendb.client.serverwide.DatabaseRecordWithEtag;
import net.ravendb.client.serverwide.operations.GetDatabaseRecordOperation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// C# verifies MaxItemsToProcess through server internals (BackgroundWorkParameters);
// the client-observable part is that the value round-trips through the database record
@DisabledOnPullRequest
public class RavenDB_22074Test extends RemoteTestBase {

    @Test
    public void expirationConfigurationShouldPersistMaxItemsToProcess() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            ExpirationConfiguration configuration = new ExpirationConfiguration();
            configuration.setDisabled(false);
            configuration.setDeleteFrequencyInSec(100L);
            configuration.setMaxItemsToProcess(10L);

            store.maintenance().send(new ConfigureExpirationOperation(configuration));

            ExpirationConfiguration stored = getRecord(store).getExpiration();
            assertThat(stored.getMaxItemsToProcess()).isEqualTo(10L);
            assertThat(stored.isDisabled()).isFalse();
            assertThat(stored.getDeleteFrequencyInSec()).isEqualTo(100L);
        }
    }

    @Test
    public void refreshConfigurationShouldPersistMaxItemsToProcess() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            RefreshConfiguration configuration = new RefreshConfiguration();
            configuration.setDisabled(false);
            configuration.setRefreshFrequencyInSec(100L);
            configuration.setMaxItemsToProcess(20L);

            store.maintenance().send(new ConfigureRefreshOperation(configuration));

            RefreshConfiguration stored = getRecord(store).getRefresh();
            assertThat(stored.getMaxItemsToProcess()).isEqualTo(20L);
            assertThat(stored.isDisabled()).isFalse();
            assertThat(stored.getRefreshFrequencyInSec()).isEqualTo(100L);
        }
    }

    @Test
    public void dataArchivalConfigurationShouldPersistMaxItemsToProcess() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            DataArchivalConfiguration configuration = new DataArchivalConfiguration();
            configuration.setDisabled(false);
            configuration.setArchiveFrequencyInSec(100L);
            configuration.setMaxItemsToProcess(30L);

            store.maintenance().send(new ConfigureDataArchivalOperation(configuration));

            DataArchivalConfiguration stored = getRecord(store).getDataArchival();
            assertThat(stored.getMaxItemsToProcess()).isEqualTo(30L);
            assertThat(stored.isDisabled()).isFalse();
            assertThat(stored.getArchiveFrequencyInSec()).isEqualTo(100L);
        }
    }

    @Test
    public void maxItemsToProcessShouldBeNullWhenNotSet() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            ExpirationConfiguration configuration = new ExpirationConfiguration();
            configuration.setDeleteFrequencyInSec(100L);

            store.maintenance().send(new ConfigureExpirationOperation(configuration));

            assertThat(getRecord(store).getExpiration().getMaxItemsToProcess()).isNull();
        }
    }

    private static DatabaseRecordWithEtag getRecord(IDocumentStore store) {
        return store.maintenance().server().send(new GetDatabaseRecordOperation(store.getDatabase()));
    }
}
