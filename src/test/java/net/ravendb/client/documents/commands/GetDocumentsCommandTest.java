package net.ravendb.client.documents.commands;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class GetDocumentsCommandTest extends RemoteTestBase {

    @Test
    public void returnsResultsAndIncludesForPascalCasedReferences() throws Exception {
        ObjectMapper mapper = new ObjectMapper();

        try (IDocumentStore store = getDocumentStore()) {
            put(store, "users/1", mapper.createObjectNode().put("Name", "Marcin").put("Age", 30).put("Pet", "users/4"));
            put(store, "users/2", mapper.createObjectNode().put("Name", "Roman").put("Age", 40).put("Pet", "users/3"));
            put(store, "users/3", mapper.createObjectNode().put("Name", "Gizmo"));
            put(store, "users/4", mapper.createObjectNode().put("Name", "Dumbo"));

            GetDocumentsCommand command = new GetDocumentsCommand(store.getConventions(),
                    new String[]{"users/1", "users/2"}, new String[]{"Pet"}, false);
            store.getRequestExecutor().execute(command);

            GetDocumentsResult result = command.getResult();

            assertThat(result).isNotNull();
            assertThat(result.getResults()).hasSize(2);
            assertThat(result.getIncludes()).isNotNull();
            assertThat(result.getIncludes().size()).isEqualTo(2);
            assertThat(result.getIncludes().get("users/3").get("Name").asText()).isEqualTo("Gizmo");
            assertThat(result.getIncludes().get("users/4").get("Name").asText()).isEqualTo("Dumbo");
            assertThat(result.getResults().get(1).get("Age").asInt()).isEqualTo(40);
        }
    }

    private static void put(IDocumentStore store, String id, ObjectNode document) {
        store.getRequestExecutor().execute(new PutDocumentCommand(store.getConventions(), id, null, document));
    }
}
