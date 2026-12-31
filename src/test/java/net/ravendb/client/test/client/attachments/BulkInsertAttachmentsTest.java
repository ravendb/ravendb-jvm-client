package net.ravendb.client.test.client.attachments;

import net.ravendb.client.RavenTestHelper;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.operations.attachments.AttachmentIteratorResult;
import net.ravendb.client.documents.operations.attachments.AttachmentRequest;
import net.ravendb.client.documents.operations.attachments.CloseableAttachmentResult;
import net.ravendb.client.documents.operations.attachments.CloseableAttachmentsResult;
import net.ravendb.client.documents.operations.counters.CountersDetail;
import net.ravendb.client.documents.operations.counters.GetCountersOperation;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.exceptions.BulkInsertInvalidOperationException;
import net.ravendb.client.infrastructure.entities.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.ByteArrayInputStream;
import java.util.*;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.*;

public class BulkInsertAttachmentsTest extends RemoteTestBase {

    @ParameterizedTest
    @CsvSource({
            "1, 32768",
            "100, 1048576",
            "100, 262144",
            "200, 131072",
            "1000, 16384"
    })
    public void storeManyAttachments(int count, int size) throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            String userId = "user/1";

            Map<String, ByteArrayInputStream> streams = new HashMap<>();

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                User user1 = new User();
                user1.setName("EGR");

                bulkInsert.store(user1, userId);

                BulkInsertOperation.AttachmentsBulkInsert attachmentsBulkInsert = bulkInsert.attachmentsFor(userId);

                for (int i = 0; i < count; i++) {
                    Random rnd = new Random();
                    byte[] bArr = new byte[size];
                    rnd.nextBytes(bArr);

                    String name = String.valueOf(i);
                    ByteArrayInputStream stream = new ByteArrayInputStream(bArr);

                    attachmentsBulkInsert.store(name, bArr);

                    streams.put(name, stream);
                }
            }

            try (IDocumentSession session = store.openSession()) {
                List<AttachmentRequest> attachmentsNames = streams
                        .keySet()
                        .stream()
                        .map(byteArrayInputStream -> new AttachmentRequest(userId, byteArrayInputStream))
                        .collect(Collectors.toList());

                int counter = 0;

                try (CloseableAttachmentsResult attachmentsResult = session.advanced().attachments().get(attachmentsNames)) {
                    while (attachmentsResult.hasNext()) {
                        counter++;
                        AttachmentIteratorResult result = attachmentsResult.next();
                        assertThat(result)
                                .isNotNull();
                        assertThat(AttachmentsStreamTest.compareStreams(result.getStream(), streams.get(result.getDetails().getName())))
                                .isTrue();
                    }
                }

                assertThat(counter)
                        .isEqualTo(count);
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
            "100, 100, 16384",
            "75, 75, 65536"
    })
    public void storeManyAttachmentsAndDocs(int count, int attachments, int size) throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Map<String, Map<String, byte[]>> streams = new HashMap<>();

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                for (int i = 0; i < count; i++) {
                    String id = "user/" + i;

                    streams.put(id, new HashMap<>());

                    User user = new User();
                    user.setName("EGR_" + i);
                    bulkInsert.store(user, id);

                    BulkInsertOperation.AttachmentsBulkInsert attachmentsBulkInsert = bulkInsert.attachmentsFor(id);

                    for (int j = 0; j < attachments; j++) {
                        Random rnd = new Random();
                        byte[] bArr = new byte[size];
                        rnd.nextBytes(bArr);
                        String name = String.valueOf(j);
                        attachmentsBulkInsert.store(name, bArr);

                        streams.get(id).put(name, bArr);
                    }
                }
            }

            for (String id : streams.keySet()) {
                try (IDocumentSession session = store.openSession()) {
                    List<AttachmentRequest> attachmentsNames = streams.get(id)
                            .keySet()
                            .stream()
                            .map(x -> new AttachmentRequest(id, x))
                            .collect(Collectors.toList());

                    int counter = 0;
                    try (CloseableAttachmentsResult attachmentsResult = session.advanced().attachments().get(attachmentsNames)) {
                        while (attachmentsResult.hasNext()) {
                            counter++;
                            AttachmentIteratorResult result = attachmentsResult.next();

                            assertThat(result)
                                    .isNotNull();

                            assertThat(AttachmentsStreamTest.compareStreams(result.getStream(),
                                    new ByteArrayInputStream(streams.get(id).get(result.getDetails().getName()))))
                                    .isTrue();
                        }
                    }
                    assertThat(counter)
                            .isEqualTo(streams.get(id).size());
                }
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
            "10, 100, 32768",
            "500, 750, 16384"
    })
    public void bulkStoreAttachmentsForRandomDocs(int count, int attachments, int size) throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Map<String, Map<String, byte[]>> streams = new HashMap<>();

            List<String> ids = new ArrayList<>();

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                for (int i = 0; i < count; i++) {
                    String id = "user/" + i;
                    ids.add(id);
                    streams.put(id, new HashMap<>());
                    User user = new User();
                    user.setName("EGR_" + i);
                    bulkInsert.store(user, id);
                }


                for (int j = 0; j < attachments; j++) {
                    Random rnd = new Random();
                    String id = ids.get(rnd.nextInt(count));
                    BulkInsertOperation.AttachmentsBulkInsert attachmentsBulkInsert = bulkInsert.attachmentsFor(id);

                    byte[] bArr = new byte[size];
                    rnd.nextBytes(bArr);

                    String name = String.valueOf(j);
                    attachmentsBulkInsert.store(name, bArr);

                    streams.get(id).put(name, bArr);
                }
            }

            for (String id : streams.keySet()) {
                try (IDocumentSession session = store.openSession()) {
                    List<AttachmentRequest> attachmentNames = streams.get(id)
                            .keySet()
                            .stream()
                            .map(x -> new AttachmentRequest(id, x))
                            .collect(Collectors.toList());

                    int counter = 0;
                    try (CloseableAttachmentsResult attachmentsResult = session.advanced().attachments().get(attachmentNames)) {
                        while (attachmentsResult.hasNext()) {
                            counter++;
                            AttachmentIteratorResult result = attachmentsResult.next();

                            assertThat(result)
                                    .isNotNull();

                            assertThat(AttachmentsStreamTest.compareStreams(result.getStream(),
                                    new ByteArrayInputStream(streams.get(id).get(result.getDetails().getName()))))
                                    .isTrue();
                        }
                    }
                    assertThat(counter)
                            .isEqualTo(streams.get(id).size());
                }
            }
        }
    }

    @Test
    public void bulkStoreAttachmentsWhileBulkStoringBigDocs() throws Exception {
        int propSize = 16 * 32 * 1024;
        int count = 16;
        int attachmentSize = propSize;
        String attachmentName = "attachmentname";

        long seed = new Random().nextLong();
        Random rnd = new Random(seed);

        try (IDocumentStore store = getDocumentStore()) {
            Map<String, byte[]> streams = new HashMap<>();

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                for (int i = 0; i < count; i++) {
                    String id = "user/" + i;
                    TestObj testObj = new TestObj();
                    testObj.setProp(generateRandomString(rnd, propSize));
                    bulkInsert.store(testObj, id);

                    byte[] bArr = new byte[attachmentSize];
                    rnd.nextBytes(bArr);
                    bulkInsert.attachmentsFor(id).store(attachmentName, bArr);

                    streams.put(id, bArr);
                }
            }

            try (IDocumentSession session = store.openSession()) {
                List<AttachmentRequest> attachmentRequests = streams.keySet()
                        .stream()
                        .map(x -> new AttachmentRequest(x, attachmentName))
                        .collect(Collectors.toList());

                int counter = 0;
                try (CloseableAttachmentsResult attachmentsResult = session.advanced().attachments().get(attachmentRequests)) {
                    while (attachmentsResult.hasNext()) {
                        counter++;
                        AttachmentIteratorResult result = attachmentsResult.next();
                        assertThat(AttachmentsStreamTest.compareStreams(result.getStream(),
                                new ByteArrayInputStream(streams.get(result.getDetails().getDocumentId()))))
                                .as("seed: " + seed)
                                .isTrue();
                    }
                }
                assertThat(counter)
                        .isEqualTo(count);
            }
        }
    }

    private static String generateRandomString(Random rnd, int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(Character.forDigit(rnd.nextInt(16), 16));
        }
        return sb.toString();
    }

    public static class TestObj {
        private String id;
        private String prop;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getProp() {
            return prop;
        }

        public void setProp(String prop) {
            this.prop = prop;
        }
    }

    @Test
    public void canHaveAttachmentBulkInsertsWithCounters() throws Exception {
        int count = 100;
        int size = 64 * 1024;

        try (IDocumentStore store = getDocumentStore()) {
            Map<String, Map<String, byte[]>> streams = new HashMap<>();
            Map<String, String> counters = new HashMap<>();
            Map<String, BulkInsertOperation.AttachmentsBulkInsert> bulks = new HashMap<>();

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                for (int i = 0; i < count; i++) {
                    String id = "user/" + i;
                    streams.put(id, new HashMap<>());
                    User user = new User();
                    user.setName("EGR_" + i);
                    bulkInsert.store(user, id);

                    bulks.put(id, bulkInsert.attachmentsFor(id));
                }

                for (Map.Entry<String, BulkInsertOperation.AttachmentsBulkInsert> bulk : bulks.entrySet()) {
                    Random rnd = new Random();
                    byte[] bArr = new byte[size];
                    rnd.nextBytes(bArr);

                    String name = bulk.getKey() + "_" + rnd.nextInt(100);
                    bulk.getValue().store(name, bArr);
                    streams.get(bulk.getKey()).put(name, bArr);

                    bulkInsert.countersFor(bulk.getKey()).increment(name);
                    counters.put(bulk.getKey(), name);
                }
            }

            for (String id : streams.keySet()) {
                try (IDocumentSession session = store.openSession()) {
                    List<AttachmentRequest> attachmentsNames = streams.get(id)
                            .keySet()
                            .stream()
                            .map(x -> new AttachmentRequest(id, x))
                            .collect(Collectors.toList());
                    int counter = 0;
                    try (CloseableAttachmentsResult closeableAttachmentsResult = session.advanced().attachments().get(attachmentsNames)) {
                        while (closeableAttachmentsResult.hasNext()) {
                            counter++;
                            AttachmentIteratorResult result = closeableAttachmentsResult.next();

                            assertThat(result)
                                    .isNotNull();

                            assertThat(AttachmentsStreamTest.compareStreams(result.getStream(),
                                    new ByteArrayInputStream(streams.get(id).get(result.getDetails().getName()))))
                                    .isTrue();
                        }
                    }
                    assertThat(counter)
                            .isEqualTo(streams.get(id).size());
                }

                CountersDetail countersDetail = store.operations().send(new GetCountersOperation(id, new String[]{counters.get(id)}));
                assertThat(countersDetail.getCounters().get(0).getTotalValue())
                        .isEqualTo(1);
            }
        }
    }

    @Test
    public void storeAsyncShouldThrowIfRunningTimeSeriesBulkInsert() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            assertThatThrownBy(() -> {
                try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                    bulkInsert.timeSeriesFor("id", "name");

                    BulkInsertOperation.AttachmentsBulkInsert bulk = bulkInsert.attachmentsFor("id");

                    bulk.store("name", new byte[5]);
                }
            })
                    .isInstanceOf(BulkInsertInvalidOperationException.class)
                    .hasMessageContaining("There is an already running time series operation, did you forget to close it?");
        }
    }

    @Test
    public void storeAsyncNullId() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            assertThatThrownBy(() -> {
                try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                    bulkInsert.attachmentsFor(null);
                }
            }).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Document id cannot be null or empty");
        }
    }

    @Test
    public void shouldUpdateDocumentChangeAfterInsertingAttachment() throws Exception {
        int count = 10;
        int attachments = 10;
        int size = 16 * 1024;

        try (IDocumentStore store = getDocumentStore()) {
            Map<String, Map<String, byte[]>> streams = new HashMap<>();
            Map<String, String> changeVectorsBefore = new HashMap<>();

            for (int i = 0; i < count; i++) {
                try (IDocumentSession session = store.openSession()) {
                    String id = "user/" + i;
                    User u = new User();
                    u.setName("EGR_" + i);
                    session.store(u, id);
                    session.saveChanges();
                    String changeVector = session.advanced().getChangeVectorFor(u);
                    changeVectorsBefore.put(id, changeVector);
                    streams.put(id, new HashMap<>());
                }
            }

            Map<String, String> changeVectorsAfter = new HashMap<>();

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                for (String id : streams.keySet()) {
                    BulkInsertOperation.AttachmentsBulkInsert attachmentsBulkInsert = bulkInsert.attachmentsFor(id);
                    for (int j = 0; j < attachments; j++) {
                        Random rnd = new Random();
                        byte[] bArr = new byte[size];
                        rnd.nextBytes(bArr);
                        String name = String.valueOf(j);
                        attachmentsBulkInsert.store(name, bArr);

                        streams.get(id).put(name, bArr);
                    }
                }
            }

            for (String id : streams.keySet()) {
                try (IDocumentSession session = store.openSession()) {
                    List<AttachmentRequest> attachmentsNames = streams.get(id)
                            .keySet()
                            .stream()
                            .map(x -> new AttachmentRequest(id, x))
                            .collect(Collectors.toList());

                    try (CloseableAttachmentsResult attachmentsResult = session.advanced().attachments().get(attachmentsNames)) {
                        assertThat(attachmentsResult.hasNext())
                                .isTrue();
                        while (attachmentsResult.hasNext()) {
                            AttachmentIteratorResult result = attachmentsResult.next();

                            assertThat(result)
                                    .isNotNull();

                            assertThat(AttachmentsStreamTest.compareStreams(result.getStream(),
                                    new ByteArrayInputStream(streams.get(id).get(result.getDetails().getName()))))
                                    .isTrue();
                        }
                    }
                }

                try (IDocumentSession session = store.openSession()) {
                    User u = session.load(User.class, id);
                    String changeVector = session.advanced().getChangeVectorFor(u);
                    changeVectorsAfter.put(id, changeVector);
                }
            }

            for (Map.Entry<String, String> kvp : changeVectorsBefore.entrySet()) {
                assertThat(changeVectorsAfter)
                        .containsKey(kvp.getKey());
                assertThat(RavenTestHelper.isChangeVectorUpdate(changeVectorsAfter.get(kvp.getKey()), kvp.getValue()))
                        .isTrue();
            }
        }
    }

    @Test
    public void storeWithContentType() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            String userId = "user/1";
            byte[] bytes = new byte[] { 1, 2, 3 };

            try (BulkInsertOperation bulkInsert = store.bulkInsert()) {
                User user = new User();
                user.setName("EGR");
                bulkInsert.store(user, userId);

                bulkInsert.attachmentsFor(userId).store("profile.png", bytes, "image/png");
            }

            try (IDocumentSession session = store.openSession();
                 CloseableAttachmentResult attachment = session.advanced().attachments().get(userId, "profile.png")) {
                assertThat(attachment.getDetails().getContentType())
                        .isEqualTo("image/png");
                assertThat(attachment.getDetails().getSize())
                        .isEqualTo(bytes.length);
                assertThat(attachment.getDetails().getRemoteParameters())
                        .isNull();
                assertThat(AttachmentsStreamTest.compareStreams(attachment.getData(), new ByteArrayInputStream(bytes)))
                        .isTrue();
            }
        }
    }
}
