package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.AI.AiConversation;
import net.ravendb.client.documents.AI.AiConversationCreationOptions;
import net.ravendb.client.documents.operations.AI.AiConnectionString;
import net.ravendb.client.documents.operations.AI.AiModelType;
import net.ravendb.client.documents.operations.AI.OpenAiSettings;
import net.ravendb.client.documents.operations.AI.agents.AddOrUpdateAiAgentOperation;
import net.ravendb.client.documents.operations.AI.agents.AiAgentConfiguration;
import net.ravendb.client.documents.operations.AI.agents.AiAgentParameter;
import net.ravendb.client.documents.operations.AI.agents.AiAgentToolQuery;
import net.ravendb.client.documents.operations.connectionStrings.PutConnectionStringOperation;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.exceptions.AiAgentParameterCollisionException;
import net.ravendb.client.exceptions.RavenException;
import net.ravendb.client.exceptions.UnsupportedAiQueryParameterException;
import net.ravendb.client.infrastructure.DisabledOnPullRequest;
import net.ravendb.client.infrastructure.EnableOnServer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class RavenDB_27289Test extends RemoteTestBase {

    private static final String OWN_HANDLE = "abc123";
    private static final String OTHER_HANDLE = "victim99";

    private static final String OPTIONAL_SCOPING_PARAMETER =
            "{\"type\":\"object\",\"properties\":{\"TelegramUsername\":{\"type\":\"string\"}},\"required\":[],\"additionalProperties\":false}";

    @EnableOnServer(thresholdVersion = "7.2.8")
    @DisabledOnPullRequest
    @Test
    public void theRefusalReachesTheClientAsItsOwnType() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            seed(store);

            // the refusal happens before the provider is contacted, so nothing has to answer at that address
            AiConnectionString connectionString = new AiConnectionString();
            connectionString.setName("fake-connection");
            connectionString.setModelType(AiModelType.Chat);
            connectionString.setOpenAiSettings(new OpenAiSettings("fake-key", "http://localhost:1/", "fake-model"));
            store.maintenance().send(new PutConnectionStringOperation<>(connectionString));

            String agentId = store.ai().createAgent(createAgent(null, "{}"), new OutputSchema()).getIdentifier();

            AiConversation chat = store.ai().conversation(agentId, "chats/",
                    new AiConversationCreationOptions().addParameter("TelegramUsername", Collections.singletonMap("Handle", OWN_HANDLE)));
            chat.setUserPrompt("show my tickets");

            Throwable thrown = unwrap(() -> chat.run().get());

            assertThat(thrown)
                    .isExactlyInstanceOf(UnsupportedAiQueryParameterException.class)
                    .hasMessageContaining("$TelegramUsername");
        }
    }

    @EnableOnServer(thresholdVersion = "7.2.8")
    @DisabledOnPullRequest
    @Test
    public void toolSchemaDeclaringTheScopingParameterAsOptionalIsRejected() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            AiAgentConfiguration agent = createAgent(OPTIONAL_SCOPING_PARAMETER, null);

            assertThatThrownBy(() -> store.maintenance().send(new AddOrUpdateAiAgentOperation(agent, new OutputSchema())))
                    .isExactlyInstanceOf(AiAgentParameterCollisionException.class)
                    .hasMessageContaining("TelegramUsername");
        }
    }

    @EnableOnServer(thresholdVersion = "7.2")
    @Test
    public void toolSampleObjectDeclaringTheScopingParameterIsRejected() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            AiAgentConfiguration agent = createAgent(null, "{\"TelegramUsername\":\"abc\"}");

            // a schema generated from a sample object lists every property under 'required', so this collision is
            // caught by the older rule, which still throws a plain InvalidOperationException
            assertThatThrownBy(() -> store.maintenance().send(new AddOrUpdateAiAgentOperation(agent, new OutputSchema())))
                    .isExactlyInstanceOf(RavenException.class);
        }
    }

    private static AiAgentConfiguration createAgent(String parametersSchema, String sampleObject) {
        AiAgentConfiguration agent = new AiAgentConfiguration("support assistant", "fake-connection",
                "You help users with their own support tickets.");

        agent.getParameters().add(new AiAgentParameter("TelegramUsername", "the handle of the sender", false));

        AiAgentToolQuery query = new AiAgentToolQuery("MyTickets", "Get the tickets of the current user",
                "from SupportTickets where TelegramHandle = $TelegramUsername limit 5");
        query.setParametersSampleObject(parametersSchema == null ? sampleObject : null);
        query.setParametersSchema(parametersSchema);

        List<AiAgentToolQuery> queries = new ArrayList<>();
        queries.add(query);
        agent.setQueries(queries);
        agent.setSampleObject("{\"Answer\":\"The answer to the query\"}");
        return agent;
    }

    private static void seed(IDocumentStore store) {
        try (IDocumentSession session = store.openSession()) {
            session.store(new SupportTicket(OWN_HANDLE, "this is my own ticket"));
            session.store(new SupportTicket(OTHER_HANDLE, "this is the secret ticket"));
            session.saveChanges();
        }
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static Throwable unwrap(ThrowingRunnable action) {
        try {
            action.run();
        } catch (ExecutionException e) {
            return e.getCause();
        } catch (Throwable e) {
            return e;
        }
        throw new AssertionError("Expected an exception to be thrown");
    }

    public static class SupportTicket {
        private String telegramHandle;
        private String subject;

        public SupportTicket() {
        }

        public SupportTicket(String telegramHandle, String subject) {
            this.telegramHandle = telegramHandle;
            this.subject = subject;
        }

        public String getTelegramHandle() {
            return telegramHandle;
        }

        public void setTelegramHandle(String telegramHandle) {
            this.telegramHandle = telegramHandle;
        }

        public String getSubject() {
            return subject;
        }

        public void setSubject(String subject) {
            this.subject = subject;
        }
    }

    public static class OutputSchema {
        private String answer = "Answer to the user question";

        public String getAnswer() {
            return answer;
        }

        public void setAnswer(String answer) {
            this.answer = answer;
        }

        private boolean relevant = true;

        public boolean isRelevant() {
            return relevant;
        }

        public void setRelevant(boolean relevant) {
            this.relevant = relevant;
        }
    }
}
