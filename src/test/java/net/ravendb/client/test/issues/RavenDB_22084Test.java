package net.ravendb.client.test.issues;

import com.fasterxml.jackson.databind.JsonNode;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.DocumentStore;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.commands.GetDocumentsCommand;
import net.ravendb.client.documents.conventions.SessionPatchBehavior;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.infrastructure.EnableOnServer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// C# RavenDB-22084 also covers SaveEnumsAsIntegers for stored entities and LINQ dictionary keys;
// Java does not store enums as integers and patches take string paths, so only the
// SaveEnumsAsIntegersForPatching part is ported. Java enums have no underlying value - the ordinal is sent.
public class RavenDB_22084Test extends RemoteTestBase {

    @Test
    public void patchOnEnumPropertyShouldSendName_JavaScript() throws Exception {
        patchOnEnumProperty(SessionPatchBehavior.JAVA_SCRIPT, false);
    }

    @Test
    public void patchOnEnumPropertyAndSaveEnumsAsIntegersForPatchingShouldWork_JavaScript() throws Exception {
        patchOnEnumProperty(SessionPatchBehavior.JAVA_SCRIPT, true);
    }

    @Test
    @EnableOnServer(thresholdVersion = "7.2")
    public void patchOnEnumPropertyShouldSendName_JsonPatch() throws Exception {
        patchOnEnumProperty(SessionPatchBehavior.JSON_PATCH, false);
    }

    @Test
    @EnableOnServer(thresholdVersion = "7.2")
    public void patchOnEnumPropertyAndSaveEnumsAsIntegersForPatchingShouldWork_JsonPatch() throws Exception {
        patchOnEnumProperty(SessionPatchBehavior.JSON_PATCH, true);
    }

    @Test
    public void withAddOrPatch() throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, SessionPatchBehavior.JAVA_SCRIPT, true)) {
            Machine entity = Machine.create();
            String id = storeEntity(store, entity);

            try (IDocumentSession session = store.openSession()) {
                session.advanced().addOrPatch(id, entity, "checks.BREAKS", Status.GOOD);
                session.saveChanges();
            }

            JsonNode checks = getRawJson(store, id).get("checks");
            assertThat(checks.get("BREAKS").isInt()).isTrue();
            assertThat(checks.get("BREAKS").asInt()).isEqualTo(Status.GOOD.ordinal());
        }
    }

    @Test
    public void withDictionaryAdderPatch_JavaScript() throws Exception {
        withDictionaryAdderPatch(SessionPatchBehavior.JAVA_SCRIPT);
    }

    @Test
    @EnableOnServer(thresholdVersion = "7.2")
    public void withDictionaryAdderPatch_JsonPatch() throws Exception {
        withDictionaryAdderPatch(SessionPatchBehavior.JSON_PATCH);
    }

    @Test
    public void withListAdderPatch_JavaScript() throws Exception {
        withListAdderPatch(SessionPatchBehavior.JAVA_SCRIPT);
    }

    @Test
    @EnableOnServer(thresholdVersion = "7.2")
    public void withListAdderPatch_JsonPatch() throws Exception {
        withListAdderPatch(SessionPatchBehavior.JSON_PATCH);
    }

    private void patchOnEnumProperty(SessionPatchBehavior behavior, boolean saveEnumsAsIntegersForPatching) throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, behavior, saveEnumsAsIntegersForPatching)) {
            Thing entity = new Thing();
            entity.setStatus(Status.NONE);
            String id = storeEntity(store, entity);

            try (IDocumentSession session = store.openSession()) {
                session.advanced().patch(id, "status", Status.BAD);
                session.saveChanges();
            }

            JsonNode status = getRawJson(store, id).get("status");
            if (saveEnumsAsIntegersForPatching) {
                assertThat(status.isInt()).isTrue();
                assertThat(status.asInt()).isEqualTo(Status.BAD.ordinal());
            } else {
                assertThat(status.isTextual()).isTrue();
                assertThat(status.asText()).isEqualTo("BAD");
            }
        }
    }

    private void withDictionaryAdderPatch(SessionPatchBehavior behavior) throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, behavior, true)) {
            String id = storeEntity(store, Machine.create());

            try (IDocumentSession session = store.openSession()) {
                Machine item = session.load(Machine.class, id);
                session.advanced().<Machine, Parts, Status>patchObject(item, "checks", dict -> dict.put(Parts.BREAKS, Status.BAD));
                session.saveChanges();
            }

            JsonNode checks = getRawJson(store, id).get("checks");
            assertThat(checks.size()).isEqualTo(3);
            assertThat(checks.get("BREAKS").isInt()).isTrue();
            assertThat(checks.get("BREAKS").asInt()).isEqualTo(Status.BAD.ordinal());
        }
    }

    private void withListAdderPatch(SessionPatchBehavior behavior) throws Exception {
        try (IDocumentStore baseStore = getDocumentStore();
             IDocumentStore store = openStore(baseStore, behavior, true)) {
            Stuff entity = new Stuff();
            entity.setParts(new ArrayList<>());
            entity.getParts().add(Parts.ENGINE);
            String id = storeEntity(store, entity);

            try (IDocumentSession session = store.openSession()) {
                Stuff item = session.load(Stuff.class, id);
                session.advanced().<Stuff, Parts>patchArray(item, "parts", parts -> parts.add(Parts.GEARS));
                session.saveChanges();
            }

            JsonNode parts = getRawJson(store, id).get("parts");
            assertThat(parts.size()).isEqualTo(2);
            assertThat(parts.get(1).isInt()).isTrue();
            assertThat(parts.get(1).asInt()).isEqualTo(Parts.GEARS.ordinal());
        }
    }

    private static IDocumentStore openStore(IDocumentStore baseStore, SessionPatchBehavior behavior, boolean saveEnumsAsIntegersForPatching) {
        DocumentStore store = new DocumentStore(baseStore.getUrls(), baseStore.getDatabase());
        store.getConventions().setSessionPatchBehavior(behavior);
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

    private static JsonNode getRawJson(IDocumentStore store, String id) {
        GetDocumentsCommand command = new GetDocumentsCommand(store.getConventions(), id, null, false);
        store.getRequestExecutor().execute(command);
        return command.getResult().getResults().get(0);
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
            machine.checks = new HashMap<>();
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

        public Status getStatus() {
            return status;
        }

        public void setStatus(Status status) {
            this.status = status;
        }
    }

    public static class Stuff {
        private List<Parts> parts;

        public List<Parts> getParts() {
            return parts;
        }

        public void setParts(List<Parts> parts) {
            this.parts = parts;
        }
    }
}
