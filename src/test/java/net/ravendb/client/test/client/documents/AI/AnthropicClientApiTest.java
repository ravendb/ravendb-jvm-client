package net.ravendb.client.test.client.documents.AI;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.AI.AiAnswer;
import net.ravendb.client.documents.AI.AiConversation;
import net.ravendb.client.documents.AI.AiConversationCreationOptions;
import net.ravendb.client.documents.AI.AiConversationResult;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.operations.AI.AiConnectionString;
import net.ravendb.client.documents.operations.AI.AiModelType;
import net.ravendb.client.documents.operations.AI.AnthropicSettings;
import net.ravendb.client.documents.operations.AI.agents.AiAgentActionRequest;
import net.ravendb.client.documents.operations.AI.agents.AiAgentChatTrimmingConfiguration;
import net.ravendb.client.documents.operations.AI.agents.AiAgentConfiguration;
import net.ravendb.client.documents.operations.AI.agents.AiAgentParameter;
import net.ravendb.client.documents.operations.AI.agents.AiAgentSummarizationByTokens;
import net.ravendb.client.documents.operations.AI.agents.AiAgentToolAction;
import net.ravendb.client.documents.operations.AI.agents.AiAgentToolQuery;
import net.ravendb.client.documents.operations.AI.agents.AiAgentToolSubAgent;
import net.ravendb.client.documents.operations.AI.agents.AiConversationDetailLevel;
import net.ravendb.client.documents.operations.AI.agents.AiConversationMessage;
import net.ravendb.client.documents.operations.AI.agents.AiConversationMessagesResult;
import net.ravendb.client.documents.operations.AI.agents.AiMessageRole;
import net.ravendb.client.documents.operations.AI.agents.GetConversationMessagesOptions;
import net.ravendb.client.documents.operations.attachments.PutAttachmentOperation;
import net.ravendb.client.documents.operations.connectionStrings.PutConnectionStringOperation;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.exceptions.AiException;
import net.ravendb.client.exceptions.TooManyTokensException;
import net.ravendb.client.infrastructure.EnableOnServer;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * Port of C# SlowTests.Server.Documents.AI.AiAgent.AnthropicClientApiTests (end-to-end AI agent tests against Claude).
 */
@Disabled("Requires a live Anthropic API key: set RAVEN_AI_INTEGRATION_ANTHROPIC_API_KEY and remove @Disabled")
@EnableOnServer(thresholdVersion = "7.2.8")
public class AnthropicClientApiTest extends RemoteTestBase {

    // same environment variable, model names and connection string name as C# GenAiAnthropicConnectorForTesting
    private static final String ANTHROPIC_API_KEY_ENV = "RAVEN_AI_INTEGRATION_ANTHROPIC_API_KEY";
    private static final String MODEL = "claude-haiku-4-5";
    // For the specific tests that need reasoning: adaptive thinking requires Claude 4.6 or later.
    private static final String SUPPORTING_REASONING_MODEL = "claude-sonnet-5-5";
    private static final String CONNECTION_STRING_NAME = "Anthropic_ConnectionString";

    public static class AgentAnswer {
        private String answer = "the answer to the user's question";

        public String getAnswer() {
            return answer;
        }

        public void setAnswer(String answer) {
            this.answer = answer;
        }
    }

    @Test
    public void agent_AddUserPrompt_MultiPart() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putConnectionString(store, defaultSettings());

            String agentId = createAgent(store, "assistant", "You answer briefly.");

            AiConversation chat = store.ai().conversation(agentId, "chats/", new AiConversationCreationOptions());
            chat.setUserPrompt("I will ask two things.");
            chat.addUserPrompt("First, what is 2+2?", "Second, name a primary colour.");
            AiAnswer<Object> r = chat.run().get();

            assertThat(r.getStatus()).isEqualTo(AiConversationResult.Done);
            assertThat(answerOf(r)).isNotEmpty();
        }
    }

    @Test
    public void agent_Attachment_Image() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putConnectionString(store, defaultSettings());

            String agentId = createAgent(store, "vision", "You describe images you are given.");

            AiConversation chat = store.ai().conversation(agentId, "chats/", new AiConversationCreationOptions());
            chat.setUserPrompt("What fruit is in this image? Answer with one word.");
            try (InputStream img = getImg("banana.png")) {
                chat.addAttachment("banana.png", img, "image/png");
                AiAnswer<Object> r = chat.run().get();
                assertThat(r.getStatus()).isEqualTo(AiConversationResult.Done);
                assertThat(answerOf(r).toLowerCase()).contains("banana");
            }
        }
    }

    @Test
    public void agent_CopyAttachmentFrom_Document() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putConnectionString(store, defaultSettings());

            try (IDocumentSession session = store.openSession()) {
                session.store(new EmptyDocument(), "docs/1");
                session.saveChanges();
            }
            try (InputStream img = getImg("heart.png")) {
                store.operations().send(new PutAttachmentOperation("docs/1", "heart.png", img, "image/png"));
            }

            String agentId = createAgent(store, "vision", "You describe images you are given.");

            AiConversation chat = store.ai().conversation(agentId, "chats/", new AiConversationCreationOptions());
            chat.setUserPrompt("What shape is in this image? Answer with one word.");
            chat.copyAttachmentFrom("docs/1", "heart.png");
            AiAnswer<Object> r = chat.run().get();

            assertThat(r.getStatus()).isEqualTo(AiConversationResult.Done);
            assertThat(answerOf(r).toLowerCase()).contains("heart");
        }
    }

    @Test
    public void agent_ActionTool_ManualLoop() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putConnectionString(store, defaultSettings());

            AiAgentConfiguration agent = new AiAgentConfiguration("assistant", CONNECTION_STRING_NAME,
                    "You help the user. When asked about the weather you MUST call the GetWeather tool.");
            agent.setIdentifier("assistant");
            AiAgentToolAction getWeather = new AiAgentToolAction("GetWeather", "Get the current weather for a city");
            getWeather.setParametersSampleObject("{\"city\":\"the city\"}");
            agent.setActions(Collections.singletonList(getWeather));
            String agentId = store.ai().createAgent(agent, new AgentAnswer()).getIdentifier();

            AiConversation chat = store.ai().conversation(agentId, "chats/", new AiConversationCreationOptions());

            chat.setOnUnhandledAction(args -> { });

            chat.setUserPrompt("What is the weather in Paris? Use your tool.");
            AiAnswer<Object> r = chat.run().get();

            assertThat(r.getStatus()).isEqualTo(AiConversationResult.ActionRequired);

            for (AiAgentActionRequest action : chat.requiredActions()) {
                chat.addActionResponse(action.getToolId(), "It is 22C and sunny.");
            }

            r = chat.run().get();

            assertThat(r.getStatus()).isEqualTo(AiConversationResult.Done);
            assertThat(answerOf(r)).isNotEmpty();
        }
    }

    @Test
    public void agent_QueryTool_AnswersFromRetrievedData_AndRemembersItNextTurn() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putConnectionString(store, defaultSettings());

            try (IDocumentSession session = store.openSession()) {
                session.store(new Product("Zyxwv Gizmo 3000", "Gadgets", "companies/1-A"));
                session.store(new Product("Qwerty Widget 77", "Gadgets", "companies/2-A"));
                session.store(new Product("Ordinary Stapler", "Office", "companies/1-A"));
                session.saveChanges();
                session.query(Product.class)
                        .whereEquals("Category", "Gadgets")
                        .andAlso()
                        .whereEquals("Company", "companies/1-A")
                        .toList();
            }
            indexes.waitForIndexing(store);

            // the model supplies the category, the server binds the company
            AiAgentConfiguration agent = new AiAgentConfiguration("shop", CONNECTION_STRING_NAME,
                    "You are a shop assistant. You do not know the catalog from memory: whenever the user asks about products, call FindProducts " +
                            "and answer only from what it returns, using exact product names.");
            agent.setIdentifier("shop");
            agent.getParameters().add(new AiAgentParameter("company", "the current company id"));
            AiAgentToolQuery findProducts = new AiAgentToolQuery("FindProducts",
                    "Find the current company's products in a given category.",
                    "from Products where Category = $category and Company = $company");
            findProducts.setParametersSampleObject("{\"category\": \"the product category to look up\"}");
            agent.setQueries(Collections.singletonList(findProducts));
            String agentId = store.ai().createAgent(agent, new AgentAnswer()).getIdentifier();

            AiConversation chat = store.ai().conversation(agentId, "chats/",
                    new AiConversationCreationOptions().addParameter("company", "companies/1-A"));
            chat.setUserPrompt("What gadgets do we sell? Give their exact names.");
            AiAnswer<Object> first = chat.run().get();

            assertThat(first.getStatus()).isEqualTo(AiConversationResult.Done);
            String firstAnswer = answerOf(first).toLowerCase();
            assertThat(firstAnswer).contains("zyxwv");          // only knowable from the query result
            assertThat(firstAnswer).doesNotContain("qwerty");   // another company's product: the bound parameter was applied

            // the next request replays the history, tool call and tool result included
            chat.setUserPrompt("Repeat the exact name of the product you just told me about.");
            AiAnswer<Object> second = chat.run().get();

            assertThat(second.getStatus()).isEqualTo(AiConversationResult.Done);
            assertThat(answerOf(second).toLowerCase()).contains("zyxwv");
        }
    }

    // Reasoning on a model that binds thinking blocks, with a tool call and an attachment, across two turns: both turns
    // complete, and no thinking signature is stored on the conversation.
    @Test
    public void agent_WithReasoning_ToolCallsAndAnAttachment_WorkAcrossTurns() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putConnectionString(store, new AnthropicSettings(apiKey(), SUPPORTING_REASONING_MODEL, null, null, "medium"));

            try (IDocumentSession session = store.openSession()) {
                session.store(new Product("Zyxwv Gizmo 3000", "Gadgets", "companies/1-A"));
                session.store(new Product("Ordinary Stapler", "Office", "companies/1-A"));
                session.saveChanges();
                session.query(Product.class)
                        .whereEquals("Company", "companies/1-A")
                        .toList();
            }
            indexes.waitForIndexing(store);

            AiAgentConfiguration agent = new AiAgentConfiguration("shop", CONNECTION_STRING_NAME,
                    "You are a shop assistant. Think through the request, call FindProducts, and answer only from what it returns, using exact product names.");
            agent.setIdentifier("shop");
            agent.getParameters().add(new AiAgentParameter("company", "the current company id"));
            AiAgentToolQuery findProducts = new AiAgentToolQuery("FindProducts", "Find the current company's products", "from Products where Company = $company");
            findProducts.setParametersSampleObject("{}");
            agent.setQueries(Collections.singletonList(findProducts));
            String agentId = store.ai().createAgent(agent, new AgentAnswer()).getIdentifier();

            AiConversation chat = store.ai().conversation(agentId, "chats/",
                    new AiConversationCreationOptions().addParameter("company", "companies/1-A"));
            chat.setUserPrompt("Which of our products would suit someone who loves gadgets? Give the exact name, and say which fruit is in the attached image.");
            try (InputStream img = getImg("banana.png")) {
                chat.addAttachment("banana.png", img, "image/png");
                AiAnswer<Object> first = chat.run().get();
                assertThat(first.getStatus()).isEqualTo(AiConversationResult.Done);
                assertThat(answerOf(first).toLowerCase()).contains("zyxwv");
            }

            chat.setUserPrompt("Repeat the exact name of that product.");
            AiAnswer<Object> second = chat.run().get();
            assertThat(second.getStatus()).isEqualTo(AiConversationResult.Done);
            assertThat(answerOf(second).toLowerCase()).contains("zyxwv");

            // C# reads the raw stored document through server internals (GetDatabase(...).DocumentsStorage.Get);
            // the public equivalent is loading the conversation document as a raw ObjectNode
            try (IDocumentSession session = store.openSession()) {
                ObjectNode conversation = session.load(ObjectNode.class, chat.getId());
                assertThat(conversation).isNotNull();
                assertThat(conversation.toString()).doesNotContain("\"signature\"");
            }
        }
    }

    // Haiku 4.5 caches only prompts of at least 4,096 tokens, hence the long system prompt.
    @Test
    public void agent_PromptCaching_SecondTurnReadsTheCache_UnlessDisabled() throws Exception {
        for (Boolean enablePromptCache : new Boolean[] { null, false }) {
            try (IDocumentStore store = getDocumentStore()) {
                AnthropicSettings settings = new AnthropicSettings(apiKey(), MODEL);
                settings.setEnablePromptCache(enablePromptCache);
                putConnectionString(store, settings);

                StringBuilder rules = new StringBuilder();
                for (int i = 0; i < 600; i++) {
                    if (i > 0) {
                        rules.append(' ');
                    }
                    rules.append("Rule ").append(i).append(": answer briefly and politely.");
                }
                String agentId = createAgent(store, "assistant", "You are a helpful assistant. " + rules);

                AiConversation chat = store.ai().conversation(agentId, "chats/", new AiConversationCreationOptions());
                chat.setUserPrompt("Say hello.");
                AiAnswer<Object> first = chat.run().get();
                assertThat(first.getStatus()).isEqualTo(AiConversationResult.Done);

                chat.setUserPrompt("Say goodbye.");
                AiAnswer<Object> second = chat.run().get();
                assertThat(second.getStatus()).isEqualTo(AiConversationResult.Done);

                if (Boolean.FALSE.equals(enablePromptCache)) {
                    assertThat(second.getUsage().getCachedTokens()).isEqualTo(0);
                } else {
                    assertThat(second.getUsage().getCachedTokens())
                            .as("expected a cache read on the second turn, usage: %s", second.getUsage())
                            .isGreaterThan(0);
                }
            }
        }
    }

    @Test
    public void agent_SubAgent() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putConnectionString(store, defaultSettings());

            // only the sub-agent knows the code word, so it can reach the answer only through the sub-agent call
            String subId = createAgent(store, "vault-agent", "The secret code word is PELICAN-42. When asked for the code word, answer with it.");

            AiAgentConfiguration parent = new AiAgentConfiguration("host", CONNECTION_STRING_NAME,
                    "You are a host. You don't know the code word; when the user asks for it, ask the vault sub-agent and repeat its answer.");
            parent.setIdentifier("host");
            parent.setSubAgents(Collections.singletonList(
                    new AiAgentToolSubAgent(subId, "Knows the secret code word. Ask it for the code word.")));
            String agentId = store.ai().createAgent(parent, new AgentAnswer()).getIdentifier();

            AiConversation chat = store.ai().conversation(agentId, "chats/", new AiConversationCreationOptions());
            chat.setUserPrompt("What is the secret code word?");
            AiAnswer<Object> r = chat.run().get();

            assertThat(r.getStatus()).isEqualTo(AiConversationResult.Done);
            assertThat(answerOf(r).toLowerCase()).contains("pelican-42");
        }
    }

    @Test
    public void agent_Summarization() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putConnectionString(store, defaultSettings());

            AiAgentConfiguration agent = new AiAgentConfiguration("assistant", CONNECTION_STRING_NAME, "You answer briefly.");
            agent.setIdentifier("assistant");
            AiAgentSummarizationByTokens tokens = new AiAgentSummarizationByTokens();
            tokens.setMaxTokensBeforeSummarization(0); // summarize every turn
            agent.setChatTrimming(new AiAgentChatTrimmingConfiguration(tokens));
            String agentId = store.ai().createAgent(agent, new AgentAnswer()).getIdentifier();

            AiConversation chat = store.ai().conversation(agentId, "chats/", new AiConversationCreationOptions());
            chat.setUserPrompt("Name a fruit.");
            AiAnswer<Object> first = chat.run().get();
            assertThat(first.getStatus()).isEqualTo(AiConversationResult.Done);

            chat.setUserPrompt("Name a vegetable."); // forces a summarization completion call through Claude
            AiAnswer<Object> second = chat.run().get();
            assertThat(second.getStatus()).isEqualTo(AiConversationResult.Done);

            // Summary-role messages only appear in the Full view.
            GetConversationMessagesOptions options = new GetConversationMessagesOptions();
            options.setConversationId(chat.getId());
            options.setDetailLevel(AiConversationDetailLevel.FULL);
            options.setPageSize(50);
            AiConversationMessagesResult messages = store.ai().getConversationMessages(options);

            assertThat(messages.getMessages())
                    .extracting(AiConversationMessage::getRole)
                    .contains(AiMessageRole.SUMMARY);
        }
    }

    @Test
    public void agent_OutputCapReached_FailsWithTooManyTokens() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putConnectionString(store, new AnthropicSettings(apiKey(), MODEL, null, 16, null));

            String agentId = createAgent(store, "writer", "You write long stories.");

            AiConversation chat = store.ai().conversation(agentId, "chats/", new AiConversationCreationOptions());
            chat.setUserPrompt("Write a 300-word story about a lighthouse.");
            AiException ex = assertThrowsAiException(catchThrowable(() -> chat.run().get()));

            assertThat(ex.toString()).contains(TooManyTokensException.class.getSimpleName());
        }
    }

    @Test
    public void agent_OutputCapReached_WhileStreaming_FailsWithTooManyTokens() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putConnectionString(store, new AnthropicSettings(apiKey(), MODEL, null, 16, null));

            String agentId = createAgent(store, "writer", "You write long stories.");

            AiConversation chat = store.ai().conversation(agentId, "chats/", new AiConversationCreationOptions());
            chat.setUserPrompt("Write a 300-word story about a lighthouse.");
            AiException ex = assertThrowsAiException(catchThrowable(() ->
                    chat.<AgentAnswer>stream(AgentAnswer::getAnswer, chunk -> CompletableFuture.completedFuture(null)).get()));

            assertThat(ex.toString()).contains(TooManyTokensException.class.getSimpleName());
        }
    }

    @Test
    public void agent_InvalidApiKey_FailsWithTheAuthenticationError() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putConnectionString(store, new AnthropicSettings("sk-ant-not-a-real-key", MODEL));

            String agentId = createAgent(store, "assistant", "You answer briefly.");

            AiConversation chat = store.ai().conversation(agentId, "chats/", new AiConversationCreationOptions());
            chat.setUserPrompt("Say hi.");
            AiException ex = assertThrowsAiException(catchThrowable(() -> chat.run().get()));

            assertThat(ex.toString()).contains("authentication_error");
        }
    }

    @Test
    public void agent_Attachment_Pdf() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            putConnectionString(store, defaultSettings());

            String agentId = createAgent(store, "reader", "You read documents you are given.");

            AiConversation chat = store.ai().conversation(agentId, "chats/", new AiConversationCreationOptions());
            chat.setUserPrompt("Which word is written in the attached PDF? Answer with that word only.");
            try (InputStream pdf = AnthropicClientApiTest.class.getResourceAsStream("/ai/RavenDB_24644/Hibernating.pdf")) {
                assertThat(pdf).isNotNull();
                chat.addAttachment("document.pdf", pdf, "application/pdf");
                AiAnswer<Object> r = chat.run().get();
                assertThat(r.getStatus()).isEqualTo(AiConversationResult.Done);
                assertThat(answerOf(r).toLowerCase()).contains("hibernating");
            }
        }
    }

    public static class Product {
        // PascalCase JSON names, so the documents match the C# test data and the agent queries (Category, Company)
        @JsonProperty("Name")
        private String name;
        @JsonProperty("Category")
        private String category;
        @JsonProperty("Company")
        private String company;

        public Product() {
        }

        public Product(String name, String category, String company) {
            this.name = name;
            this.category = category;
            this.company = company;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getCategory() {
            return category;
        }

        public void setCategory(String category) {
            this.category = category;
        }

        public String getCompany() {
            return company;
        }

        public void setCompany(String company) {
            this.company = company;
        }
    }

    // stands in for the C# anonymous empty object; a bean needs at least one property to serialize
    public static class EmptyDocument {
        private String name;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }

    private static String apiKey() {
        return System.getenv(ANTHROPIC_API_KEY_ENV);
    }

    private static AnthropicSettings defaultSettings() {
        return new AnthropicSettings(apiKey(), MODEL);
    }

    private static void putConnectionString(IDocumentStore store, AnthropicSettings settings) {
        AiConnectionString connectionString = new AiConnectionString();
        connectionString.setName(CONNECTION_STRING_NAME);
        connectionString.setIdentifier(UUID.randomUUID().toString());
        connectionString.setModelType(AiModelType.Chat);
        connectionString.setAnthropicSettings(settings);
        store.maintenance().send(new PutConnectionStringOperation<>(connectionString));
    }

    private static String createAgent(IDocumentStore store, String identifier, String systemPrompt) {
        AiAgentConfiguration agent = new AiAgentConfiguration(identifier, CONNECTION_STRING_NAME, systemPrompt);
        agent.setIdentifier(identifier);
        return store.ai().createAgent(agent, new AgentAnswer()).getIdentifier();
    }

    // like run() elsewhere in the Java client tests, the structured answer arrives as a map
    @SuppressWarnings("unchecked")
    private static String answerOf(AiAnswer<?> answer) {
        assertThat(answer.getAnswer()).isInstanceOf(Map.class);
        return (String) ((Map<String, Object>) answer.getAnswer()).get("answer");
    }

    // the future surfaces the server failure as the cause of an ExecutionException
    private static AiException assertThrowsAiException(Throwable thrown) {
        assertThat(thrown).isInstanceOf(ExecutionException.class);
        assertThat(thrown.getCause()).isInstanceOf(AiException.class);
        return (AiException) thrown.getCause();
    }

    private static InputStream getImg(String name) throws FileNotFoundException {
        String resourceName = "/ai/RavenDB_24648/" + name;
        InputStream stream = AnthropicClientApiTest.class.getResourceAsStream(resourceName);
        if (stream == null) {
            throw new FileNotFoundException("Test resource not found: " + resourceName);
        }
        return stream;
    }
}
