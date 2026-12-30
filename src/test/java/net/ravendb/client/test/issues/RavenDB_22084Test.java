package net.ravendb.client.test.issues;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.commands.GetDocumentsCommand;
import net.ravendb.client.documents.conventions.SessionPatchBehavior;
import net.ravendb.client.documents.operations.PatchOperation;
import net.ravendb.client.documents.operations.PatchRequest;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.extensions.JsonExtensions;
import net.ravendb.client.infrastructure.EnableOnServer;
import net.ravendb.client.primitives.SharpAwareJacksonAnnotationIntrospector;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Java enums have no underlying value, so the ordinal is written when enums are saved as integers.
// Status (NONE, GOOD, BAD) matches the C# values; Parts does not (C# uses ENGINE = 42, GEARS = 102, BREAKS = 206).
public class RavenDB_22084Test extends RemoteTestBase {

    @Test
    public void storeOnDictionaryWithEnumKeyShouldWork() throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, SessionPatchBehavior.JAVA_SCRIPT, false, false)) {
            String id = storeEntity(store, Machine.create());

            assertThat(getRawJson(store, id))
                    .isEqualTo("{\"checks\":{\"ENGINE\":\"GOOD\",\"GEARS\":\"GOOD\"}}");
        }
    }

    @Test
    public void storeOnDictionaryWithEnumKeyAndSaveEnumsAsIntegersShouldWork() throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, SessionPatchBehavior.JAVA_SCRIPT, true, false)) {
            String id = storeEntity(store, Machine.create());

            assertThat(getRawJson(store, id))
                    .isEqualTo("{\"checks\":{\"ENGINE\":1,\"GEARS\":1}}");
        }
    }

    @Test
    public void patchOnDictionaryWithEnumKeyShouldWork() throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, SessionPatchBehavior.JAVA_SCRIPT, false, false)) {
            String id = storeEntity(store, Machine.create());

            assertThat(getRawJson(store, id))
                    .isEqualTo("{\"checks\":{\"ENGINE\":\"GOOD\",\"GEARS\":\"GOOD\"}}");

            try (IDocumentSession session = store.openSession()) {
                session.advanced().patch(id, "checks.ENGINE", Status.BAD);
                session.saveChanges();
            }

            assertThat(getRawJson(store, id))
                    .isEqualTo("{\"checks\":{\"ENGINE\":\"BAD\",\"GEARS\":\"GOOD\"}}");
        }
    }

    @Test
    public void patchOnDictionaryWithEnumKeyAndSaveEnumsAsIntegersShouldBeInconsistent() throws Exception {
        // https://github.com/ravendb/ravendb/pull/18530#discussion_r1612819842
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, SessionPatchBehavior.JAVA_SCRIPT, true, false)) {
            String id = storeEntity(store, Machine.create());

            assertThat(getRawJson(store, id))
                    .isEqualTo("{\"checks\":{\"ENGINE\":1,\"GEARS\":1}}");

            try (IDocumentSession session = store.openSession()) {
                session.advanced().patch(id, "checks.ENGINE", Status.BAD);
                session.saveChanges();
            }

            assertThat(getRawJson(store, id))
                    .isEqualTo("{\"checks\":{\"ENGINE\":\"BAD\",\"GEARS\":1}}");
        }
    }

    @Test
    public void patchOnDictionaryWithEnumKeyAndSaveEnumsAsIntegersAndSaveEnumsAsIntegersForPatchingShouldWork() throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, SessionPatchBehavior.JAVA_SCRIPT, true, true)) {
            String id = storeEntity(store, Machine.create());

            try (IDocumentSession session = store.openSession()) {
                session.advanced().patch(id, "checks.ENGINE", Status.BAD);
                session.saveChanges();
            }

            assertThat(getRawJson(store, id))
                    .isEqualTo("{\"checks\":{\"ENGINE\":2,\"GEARS\":1}}");
        }
    }

    @Test
    public void patchOnEnumPropertyAndSaveEnumsAsIntegersShouldBeInconsistent() throws Exception {
        patchOnEnumProperty(SessionPatchBehavior.JAVA_SCRIPT, false);
    }

    @Test
    @EnableOnServer(thresholdVersion = "7.2")
    public void patchOnEnumPropertyAndSaveEnumsAsIntegersShouldBeInconsistent_JsonPatch() throws Exception {
        patchOnEnumProperty(SessionPatchBehavior.JSON_PATCH, false);
    }

    @Test
    public void patchOnEnumPropertyAndSaveEnumsAsIntegersAndSaveEnumsAsIntegersForPatchingShouldWork() throws Exception {
        patchOnEnumProperty(SessionPatchBehavior.JAVA_SCRIPT, true);
    }

    @Test
    @EnableOnServer(thresholdVersion = "7.2")
    public void patchOnEnumPropertyAndSaveEnumsAsIntegersAndSaveEnumsAsIntegersForPatchingShouldWork_JsonPatch() throws Exception {
        patchOnEnumProperty(SessionPatchBehavior.JSON_PATCH, true);
    }

    @Test
    public void withAddOrPatch() throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, SessionPatchBehavior.JAVA_SCRIPT, true, true)) {
            Machine entity = Machine.create();
            String id = storeEntity(store, entity);

            try (IDocumentSession session = store.openSession()) {
                session.advanced().addOrPatch(id, entity, "checks.BREAKS", Status.GOOD);
                session.saveChanges();
            }

            assertThat(getRawJson(store, id))
                    .isEqualTo("{\"checks\":{\"ENGINE\":1,\"GEARS\":1,\"BREAKS\":1}}");
        }
    }

    @Test
    public void withDictionaryAdderPatch() throws Exception {
        withDictionaryAdderPatch(SessionPatchBehavior.JAVA_SCRIPT);
    }

    @Test
    @EnableOnServer(thresholdVersion = "7.2")
    public void withDictionaryAdderPatch_JsonPatch() throws Exception {
        withDictionaryAdderPatch(SessionPatchBehavior.JSON_PATCH);
    }

    @Test
    public void withListAdderPatch() throws Exception {
        withListAdderPatch(SessionPatchBehavior.JAVA_SCRIPT);
    }

    @Test
    @EnableOnServer(thresholdVersion = "7.2")
    public void withListAdderPatch_JsonPatch() throws Exception {
        withListAdderPatch(SessionPatchBehavior.JSON_PATCH);
    }

    // not in C# RavenDB-22084: expected values follow C# TypeConverter.ToBlittableSupportedType,
    // which writes enums inside patch values (also inside collections and maps) by name
    @Test
    public void patchWithEnumsInsideCollectionAndSaveEnumsAsIntegersShouldWriteNames() throws Exception {
        patchWithEnumsInsideCollection(false);
    }

    @Test
    public void patchWithEnumsInsideCollectionAndSaveEnumsAsIntegersAndSaveEnumsAsIntegersForPatchingShouldWriteNames() throws Exception {
        patchWithEnumsInsideCollection(true);
    }

    @Test
    public void patchOperationWithEnumValueAndSaveEnumsAsIntegersShouldWriteName() throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, SessionPatchBehavior.JAVA_SCRIPT, true, false)) {
            String id = storeEntity(store, Thing.create());

            PatchRequest patchRequest = PatchRequest.forScript("this.status = args.status;");
            patchRequest.setValues(Collections.singletonMap("status", Status.BAD));
            store.operations().send(new PatchOperation(id, null, patchRequest));

            assertThat(getRawJson(store, id))
                    .isEqualTo("{\"status\":\"BAD\"}");
        }
    }

    // not in C# RavenDB-22084: WRITE_ENUMS_USING_INDEX enabled on the user's own mapper, saveEnumsAsIntegers is off.
    // C# writes enums in patches by name unless SaveEnumsAsIntegersForPatching is set
    @Test
    public void patchWithWriteEnumsUsingIndexOnEntityMapperShouldWriteNames() throws Exception {
        patchWithWriteEnumsUsingIndexOnEntityMapper(SessionPatchBehavior.JAVA_SCRIPT, false);
    }

    @Test
    @EnableOnServer(thresholdVersion = "7.2")
    public void patchWithWriteEnumsUsingIndexOnEntityMapperShouldWriteNames_JsonPatch() throws Exception {
        patchWithWriteEnumsUsingIndexOnEntityMapper(SessionPatchBehavior.JSON_PATCH, false);
    }

    @Test
    public void patchWithWriteEnumsUsingIndexOnEntityMapperAndSaveEnumsAsIntegersForPatchingShouldWriteIntegers() throws Exception {
        patchWithWriteEnumsUsingIndexOnEntityMapper(SessionPatchBehavior.JAVA_SCRIPT, true);
    }

    @Test
    @EnableOnServer(thresholdVersion = "7.2")
    public void patchWithWriteEnumsUsingIndexOnEntityMapperAndSaveEnumsAsIntegersForPatchingShouldWriteIntegers_JsonPatch() throws Exception {
        patchWithWriteEnumsUsingIndexOnEntityMapper(SessionPatchBehavior.JSON_PATCH, true);
    }

    @Test
    public void setEntityMapperAfterInitializeShouldThrow() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            assertThatThrownBy(() -> store.getConventions().setEntityMapper(JsonExtensions.getDefaultEntityMapper()))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    public void saveEnumsAsIntegersWithNonCopyableEntityMapperShouldThrowOnInitialize() throws Exception {
        try (IDocumentStore baseStore = getDocumentStore()) {
            DocumentStore store = new DocumentStore(baseStore.getUrls(), baseStore.getDatabase());
            try {
                store.getConventions().setEntityMapper(new NonCopyableEntityMapper());
                store.getConventions().setSaveEnumsAsIntegers(true);

                assertThatThrownBy(store::initialize)
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining(NonCopyableEntityMapper.class.getName())
                        .hasMessageContaining("WRITE_ENUMS_USING_INDEX");
            } finally {
                store.close();
            }
        }
    }

    @Test
    public void saveEnumsAsIntegersWithNonCopyableEntityMapperAndWriteEnumsUsingIndexShouldWork() throws Exception {
        try (IDocumentStore baseStore = getDocumentStore()) {
            NonCopyableEntityMapper mapper = new NonCopyableEntityMapper();
            mapper.enable(SerializationFeature.WRITE_ENUMS_USING_INDEX);

            try (DocumentStore store = new DocumentStore(baseStore.getUrls(), baseStore.getDatabase())) {
                store.getConventions().setEntityMapper(mapper);
                store.getConventions().setSaveEnumsAsIntegers(true);
                store.initialize();

                assertThat(store.getConventions().getEntityMapper())
                        .isSameAs(mapper);

                String id = storeEntity(store, Machine.create());

                assertThat(getRawJson(store, id))
                        .isEqualTo("{\"checks\":{\"ENGINE\":1,\"GEARS\":1}}");
            }
        }
    }

    // ObjectMapper subclass without a copy() override - Jackson's copy() throws IllegalStateException for it
    private static class NonCopyableEntityMapper extends ObjectMapper {
        NonCopyableEntityMapper() {
            disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
            setAnnotationIntrospector(new SharpAwareJacksonAnnotationIntrospector());
        }
    }

    private void patchWithEnumsInsideCollection(boolean saveEnumsAsIntegersForPatching) throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, SessionPatchBehavior.JAVA_SCRIPT, true, saveEnumsAsIntegersForPatching)) {
            String stuffId = storeEntity(store, Stuff.create());
            String machineId = storeEntity(store, Machine.create());

            try (IDocumentSession session = store.openSession()) {
                session.advanced().patch(stuffId, "parts", Arrays.asList(Parts.ENGINE, Parts.GEARS));

                Map<Parts, Status> checks = new EnumMap<>(Parts.class);
                checks.put(Parts.ENGINE, Status.BAD);
                session.advanced().patch(machineId, "checks", checks);

                session.saveChanges();
            }

            assertThat(getRawJson(store, stuffId))
                    .isEqualTo("{\"parts\":[\"ENGINE\",\"GEARS\"]}");
            assertThat(getRawJson(store, machineId))
                    .isEqualTo("{\"checks\":{\"ENGINE\":\"BAD\"}}");
        }
    }

    private void patchWithWriteEnumsUsingIndexOnEntityMapper(SessionPatchBehavior behavior, boolean saveEnumsAsIntegersForPatching) throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             DocumentStore store = new DocumentStore(baseStore.getUrls(), baseStore.getDatabase())) {
            ObjectMapper mapper = JsonExtensions.getDefaultEntityMapper();
            mapper.enable(SerializationFeature.WRITE_ENUMS_USING_INDEX);

            store.getConventions().setEntityMapper(mapper);
            store.getConventions().setSessionPatchBehavior(behavior);
            store.getConventions().setSaveEnumsAsIntegersForPatching(saveEnumsAsIntegersForPatching);
            store.initialize();

            String thingId = storeEntity(store, Thing.create());
            String stuffId = storeEntity(store, Stuff.create());
            String machineId = storeEntity(store, Machine.create());

            try (IDocumentSession session = store.openSession()) {
                session.advanced().patch(thingId, "status", Status.BAD);
                session.advanced().<Stuff, Parts>patchArray(stuffId, "parts", parts -> parts.add(Parts.GEARS));
                session.advanced().<Machine, Parts, Status>patchObject(machineId, "checks", checks -> checks.put(Parts.GEARS, Status.BAD));
                session.saveChanges();
            }

            assertThat(getRawJson(store, thingId))
                    .isEqualTo(saveEnumsAsIntegersForPatching ? "{\"status\":2}" : "{\"status\":\"BAD\"}");
            assertThat(getRawJson(store, stuffId))
                    .isEqualTo(saveEnumsAsIntegersForPatching ? "{\"parts\":[0,1]}" : "{\"parts\":[0,\"GEARS\"]}");

            JsonNode checks = getRawDocument(store, machineId).get("checks");
            assertThat(checks.size()).isEqualTo(2);
            assertThat(checks.get("ENGINE").toString()).isEqualTo("1");
            assertThat(checks.get("GEARS").toString()).isEqualTo(saveEnumsAsIntegersForPatching ? "2" : "\"BAD\"");
        }
    }

    private void patchOnEnumProperty(SessionPatchBehavior behavior, boolean saveEnumsAsIntegersForPatching) throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, behavior, true, saveEnumsAsIntegersForPatching)) {
            String id = storeEntity(store, Thing.create());

            assertThat(getRawJson(store, id))
                    .isEqualTo("{\"status\":0}");

            try (IDocumentSession session = store.openSession()) {
                session.advanced().patch(id, "status", Status.BAD);
                session.saveChanges();
            }

            assertThat(getRawJson(store, id))
                    .isEqualTo(saveEnumsAsIntegersForPatching ? "{\"status\":2}" : "{\"status\":\"BAD\"}");
        }
    }

    private void withDictionaryAdderPatch(SessionPatchBehavior behavior) throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, behavior, true, true)) {
            String id = storeEntity(store, Machine.create());

            try (IDocumentSession session = store.openSession()) {
                Machine item = session.load(Machine.class, id);
                session.advanced().<Machine, Parts, Status>patchObject(item, "checks", dict -> dict.put(Parts.BREAKS, Status.BAD));
                session.saveChanges();
            }

            JsonNode checks = getRawDocument(store, id).get("checks");
            assertThat(checks.size()).isEqualTo(3);

            assertThat(checks.get("ENGINE").isInt()).isTrue();
            assertThat(checks.get("ENGINE").asInt()).isEqualTo(1);

            assertThat(checks.get("GEARS").isInt()).isTrue();
            assertThat(checks.get("GEARS").asInt()).isEqualTo(1);

            assertThat(checks.get("BREAKS").isInt()).isTrue();
            assertThat(checks.get("BREAKS").asInt()).isEqualTo(2);
        }
    }

    private void withListAdderPatch(SessionPatchBehavior behavior) throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, behavior, true, true)) {
            String id = storeEntity(store, Stuff.create());

            try (IDocumentSession session = store.openSession()) {
                Stuff item = session.load(Stuff.class, id);
                session.advanced().<Stuff, Parts>patchArray(item, "parts", parts -> parts.add(Parts.GEARS));
                session.saveChanges();
            }

            // C# expects [42,102] - Java writes the ordinals of ENGINE and GEARS
            assertThat(getRawJson(store, id))
                    .isEqualTo("{\"parts\":[0,1]}");
        }
    }

    private static IDocumentStore openStore(IDocumentStore baseStore, SessionPatchBehavior behavior,
                                            boolean saveEnumsAsIntegers, boolean saveEnumsAsIntegersForPatching) {
        DocumentStore store = new DocumentStore(baseStore.getUrls(), baseStore.getDatabase());
        store.getConventions().setSessionPatchBehavior(behavior);
        store.getConventions().setSaveEnumsAsIntegers(saveEnumsAsIntegers);
        store.getConventions().setSaveEnumsAsIntegersForPatching(saveEnumsAsIntegersForPatching);
        store.initialize();
        return store;
    }

    private static String storeEntity(IDocumentStore store, Object entity) {
        try (IDocumentSession session = store.openSession()) {
            session.store(entity);
            session.saveChanges();
            return session.advanced().getDocumentId(entity);
        }
    }

    private static ObjectNode getRawDocument(IDocumentStore store, String id) {
        GetDocumentsCommand command = new GetDocumentsCommand(store.getConventions(), id, null, false);
        store.getRequestExecutor().execute(command);
        ObjectNode document = (ObjectNode) command.getResult().getResults().get(0);
        document.remove("@metadata");
        return document;
    }

    private static String getRawJson(IDocumentStore store, String id) {
        return getRawDocument(store, id).toString();
    }

    public enum Parts {
        ENGINE,
        GEARS,
        BREAKS
    }

    public enum Status {
        NONE,
        GOOD,
        BAD
    }

    public static class Machine {
        private Map<Parts, Status> checks;

        public static Machine create() {
            Machine machine = new Machine();
            machine.checks = new EnumMap<>(Parts.class);
            machine.checks.put(Parts.ENGINE, Status.GOOD);
            machine.checks.put(Parts.GEARS, Status.GOOD);
            return machine;
        }

        public Map<Parts, Status> getChecks() {
            return checks;
        }

        public void setChecks(Map<Parts, Status> checks) {
            this.checks = checks;
        }
    }

    public static class Thing {
        private Status status;

        public static Thing create() {
            Thing thing = new Thing();
            thing.status = Status.NONE;
            return thing;
        }

        public Status getStatus() {
            return status;
        }

        public void setStatus(Status status) {
            this.status = status;
        }
    }

    public static class Stuff {
        private List<Parts> parts;

        public static Stuff create() {
            Stuff stuff = new Stuff();
            stuff.parts = new ArrayList<>();
            stuff.parts.add(Parts.ENGINE);
            return stuff;
        }

        public List<Parts> getParts() {
            return parts;
        }

        public void setParts(List<Parts> parts) {
            this.parts = parts;
        }
    }
}
