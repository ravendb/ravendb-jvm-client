package net.ravendb.client.test.client.documents.AI;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.AI.AiConversation;
import net.ravendb.client.documents.AI.AiConversationCreationOptions;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.operations.AI.agents.AiAgentArtificialActionResponse;
import net.ravendb.client.infrastructure.EnableOnServer;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Port of the Node.js Ported/Documents/Operations/AiArtificialActionsTest.
 * Like the Node test, it inspects the conversation's pending artificial actions (private state).
 */
@EnableOnServer(thresholdVersion = "7.1")
public class AiArtificialActionsTest extends RemoteTestBase {

    @Test
    public void addArtificialActionWithResponseValidatesInputs() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            AiConversation conv = store.ai().conversation("agents/1-A", "conversations/100|", new AiConversationCreationOptions());

            // C# ValidationMethods.AssertNotNullOrEmpty message (Node: "toolId cannot be empty")
            assertThatThrownBy(() -> conv.addArtificialActionWithResponse("", "x"))
                    .hasMessageContaining("toolId cannot be null or empty");

            assertThatThrownBy(() -> conv.addArtificialActionWithResponse("tool-1", ""))
                    .hasMessageContaining("actionResponse cannot be null or empty");

            // valid usage should not throw
            conv.addArtificialActionWithResponse("tool-1", "some result");

            List<AiAgentArtificialActionResponse> actions = artificialActions(conv);
            assertThat(actions).hasSize(1);
            assertThat(actions.get(0).toolId).isEqualTo("tool-1");
            assertThat(actions.get(0).content).isEqualTo("some result");
        }
    }

    @Test
    public void addArtificialActionWithResponseObjectSerializesObjectsUsingJson() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            AiConversation conv = store.ai().conversation("agents/1-A", "conversations/101|", new AiConversationCreationOptions());

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("recommend", false);
            payload.put("reason", "too expensive");
            conv.addArtificialActionWithResponse("GetUserPreferences", payload);

            List<AiAgentArtificialActionResponse> actions = artificialActions(conv);
            assertThat(actions).hasSize(1);
            AiAgentArtificialActionResponse entry = actions.get(0);
            assertThat(entry.toolId).isEqualTo("GetUserPreferences");

            JsonNode parsed = new ObjectMapper().readTree(entry.content);
            assertThat(parsed.get("recommend").isBoolean()).isTrue();
            assertThat(parsed.get("recommend").asBoolean()).isFalse();
            assertThat(parsed.get("reason").asText()).isEqualTo("too expensive");
        }
    }

    @SuppressWarnings("unchecked")
    private static List<AiAgentArtificialActionResponse> artificialActions(AiConversation conv) throws Exception {
        Field field = AiConversation.class.getDeclaredField("artificialActions");
        field.setAccessible(true);
        return (List<AiAgentArtificialActionResponse>) field.get(conv);
    }
}
