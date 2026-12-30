package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.serverwide.DatabaseRecord;
import net.ravendb.client.serverwide.operations.DatabaseRecordBuilder;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class RavenDB_3420Test extends RemoteTestBase {

    @Test
    public void bulk_insert_sharded() throws Exception {
        try (IDocumentStore store = getDocumentStore("sharded_db", false, null, RavenDB_3420Test::shard)) {
            Profile entity1 = profile("bulk1", "Hila", "Shard1");
            Profile entity2 = profile(null, "Jay", "Shard2");
            Profile entity3 = profile(null, "Jay", "Shard1");

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                bulkInsert.store(entity1, "Shard1/bulk1");
                bulkInsert.store(entity2, "Shard2/profiles/1");
                bulkInsert.store(entity3, "Shard1/profiles/2");
            }

            try (IDocumentSession session = store.openSession()) {
                assertThat(session.load(Profile.class, "Shard1/bulk1").getLocation())
                        .isEqualTo("Shard1");
                assertThat(session.load(Profile.class, "Shard1/profiles/2").getLocation())
                        .isEqualTo("Shard1");
                assertThat(session.query(Profile.class).waitForNonStaleResults().toList())
                        .hasSize(3);
            }

            try (IDocumentSession session = store.openSession()) {
                assertThat(session.load(Profile.class, "Shard2/profiles/1").getLocation())
                        .isEqualTo("Shard2");
                assertThat(session.query(Profile.class).waitForNonStaleResults().toList())
                        .hasSize(3);
            }
        }
    }

    private static void shard(DatabaseRecord record) {
        record.setSharding(DatabaseRecordBuilder.create().sharded(record.getDatabaseName(), b ->
                b.addShard(0, s -> s.addNode("A"))
                        .addShard(1, s -> s.addNode("A"))
                        .addShard(2, s -> s.addNode("A"))
                        .orchestrator(o -> o.addNode("A"))
        ).toDatabaseRecord().getSharding());
    }

    private static Profile profile(String id, String name, String location) {
        Profile profile = new Profile();
        profile.setId(id);
        profile.setName(name);
        profile.setLocation(location);
        return profile;
    }

    public static class Profile {
        private String id;
        private String name;
        private String location;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getLocation() {
            return location;
        }

        public void setLocation(String location) {
            this.location = location;
        }
    }
}
