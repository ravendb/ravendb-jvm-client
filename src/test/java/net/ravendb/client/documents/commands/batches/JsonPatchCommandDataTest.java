package net.ravendb.client.documents.commands.batches;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.conventions.DocumentConventions;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.documents.session.InMemoryDocumentSessionOperations;
import net.ravendb.client.extensions.JsonExtensions;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class JsonPatchCommandDataTest extends RemoteTestBase {

    private static final ObjectMapper MAPPER = JsonExtensions.getDefaultMapper();

    @Test
    public void serializesToTheBatchWireFormat() throws Exception {
        JsonPatchDocument patch = new JsonPatchDocument()
                .add("/name", "Updated")
                .replace("/tags/1", "B")
                .remove("/settings/lang")
                .add("/tags/-", null)
                .move("/a", "/b")
                .copy("/c", "/d")
                .test("/age", 25);

        JsonPatchCommandData command = new JsonPatchCommandData("users/1", patch);

        JsonNode expected = MAPPER.readTree(("{'Id':'users/1','ChangeVector':null," +
                "'JsonPatch':{'Operations':[" +
                "{'op':'add','path':'/name','value':'Updated'}," +
                "{'op':'replace','path':'/tags/1','value':'B'}," +
                "{'op':'remove','path':'/settings/lang'}," +
                "{'op':'add','path':'/tags/-','value':null}," +
                "{'op':'move','from':'/a','path':'/b'}," +
                "{'op':'copy','from':'/c','path':'/d'}," +
                "{'op':'test','path':'/age','value':25}]}," +
                "'ReturnDocument':false,'Type':'JsonPatch'}").replace('\'', '"'));

        assertThat(serialize(command)).isEqualTo(expected);
    }

    @Test
    public void serializesObjectValuesAsPlainObjectLiterals() throws Exception {
        Address address = new Address();
        address.setCity("Hadera");
        address.setCountry("IL");

        JsonPatchCommandData command = new JsonPatchCommandData("users/1", new JsonPatchDocument().add("/address", address));

        JsonNode value = serialize(command).get("JsonPatch").get("Operations").get(0).get("value");
        assertThat(value).isEqualTo(MAPPER.readTree("{\"city\":\"Hadera\",\"country\":\"IL\"}"));
    }

    @Test
    public void validatesId() {
        assertThatThrownBy(() -> new JsonPatchCommandData(null, new JsonPatchDocument()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Id cannot be null");
    }

    @Test
    public void returnsTheDocumentOnlyWhenTheSessionTracksIt() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            JsonPatchCommandData command = new JsonPatchCommandData("users/1", new JsonPatchDocument().add("/name", "x"));

            try (IDocumentSession session = store.openSession()) {
                session.store(new Address(), "users/1");
                command.onBeforeSaveChanges((InMemoryDocumentSessionOperations) session);
            }
            assertThat(serialize(command).get("ReturnDocument").asBoolean()).isTrue();

            try (IDocumentSession session = store.openSession()) {
                command.onBeforeSaveChanges((InMemoryDocumentSessionOperations) session);
            }
            assertThat(serialize(command).get("ReturnDocument").asBoolean()).isFalse();
        }
    }

    private static JsonNode serialize(ICommandData command) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (JsonGenerator generator = MAPPER.getFactory().createGenerator(output)) {
            command.serialize(generator, new DocumentConventions());
        }
        return MAPPER.readTree(output.toByteArray());
    }

    public static class Address {
        private String city;
        private String country;

        public String getCity() {
            return city;
        }

        public void setCity(String city) {
            this.city = city;
        }

        public String getCountry() {
            return country;
        }

        public void setCountry(String country) {
            this.country = country;
        }
    }
}
