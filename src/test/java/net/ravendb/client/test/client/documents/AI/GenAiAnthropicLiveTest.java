package net.ravendb.client.test.client.documents.AI;

import com.fasterxml.jackson.annotation.JsonProperty;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.operations.AI.AddGenAiOperation;
import net.ravendb.client.documents.operations.AI.AiConnectionString;
import net.ravendb.client.documents.operations.AI.AiModelType;
import net.ravendb.client.documents.operations.AI.AnthropicSettings;
import net.ravendb.client.documents.operations.AI.GenAiConfiguration;
import net.ravendb.client.documents.operations.AI.GenAiTransformation;
import net.ravendb.client.documents.operations.connectionStrings.PutConnectionStringOperation;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.infrastructure.EnableOnServer;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Port of C# SlowTests.Server.Documents.AI.GenAi.GenAiAnthropicLive (GenAI ETL with Claude).
 */
@Disabled("Requires a live Anthropic API key: set RAVEN_AI_INTEGRATION_ANTHROPIC_API_KEY and remove @Disabled")
@EnableOnServer(thresholdVersion = "7.2.8")
public class GenAiAnthropicLiveTest extends RemoteTestBase {

    // same environment variable, model and names as C# GenAiAnthropicConnectorForTesting
    private static final String ANTHROPIC_API_KEY_ENV = "RAVEN_AI_INTEGRATION_ANTHROPIC_API_KEY";
    private static final String MODEL = "claude-haiku-4-5";
    private static final String CONNECTION_STRING_NAME = "Anthropic_ConnectionString";
    private static final String TASK_NAME = "Anthropic_AiIntegrationTask";

    @Test
    public void claude_ClassifiesSpam_AndUpdateScriptAppliesStructuredOutput() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            AiConnectionString connection = new AiConnectionString();
            connection.setName(CONNECTION_STRING_NAME);
            connection.setIdentifier(UUID.randomUUID().toString());
            connection.setModelType(AiModelType.Chat);
            connection.setAnthropicSettings(new AnthropicSettings(System.getenv(ANTHROPIC_API_KEY_ENV), MODEL));
            store.maintenance().send(new PutConnectionStringOperation<>(connection));

            GenAiConfiguration config = new GenAiConfiguration();
            config.setName(TASK_NAME);
            config.setConnectionStringName(CONNECTION_STRING_NAME);
            config.setPrompt("You are a spam classifier for blog comments. Decide whether the given comment is spam.");
            config.setCollection("BlogPosts");
            config.setIdentifier("claude-spam-check");
            config.setSampleObject("{\"Blocked\":true,\"Reason\":\"Short reason for the decision\"}");
            config.setUpdateScript("\n" +
                    "    const idx = this.Comments.findIndex(c => c.Id == $input.Id);\n" +
                    "    if (idx >= 0 && $output.Blocked)\n" +
                    "        this.Comments.splice(idx, 1);\n" +
                    "    ");
            GenAiTransformation transformation = new GenAiTransformation();
            transformation.setScript("for (const c of this.Comments) ai.genContext({ Id: c.Id, Text: c.Text });");
            config.setGenAiTransformation(transformation);

            store.maintenance().send(new AddGenAiOperation(config));

            String docId = "posts/1";
            try (IDocumentSession session = store.openSession()) {
                session.store(new BlogPost("Understanding RavenDB indexing", new ArrayList<>(Arrays.asList(
                        new BlogComment("spam", "FREE CRYPTO AIRDROP!!! Claim your $$$ now at scamcoin.fake — limited time, act quick!", "bot"),
                        new BlogComment("legit", "Great write-up, this finally made map/reduce indexes click for me. Thanks!", "alex")
                ))), docId);
                session.saveChanges();
            }

            // C# waits on Etl.WaitForEtlToComplete (a server-side ETL notification); the Java client has no public
            // equivalent, so poll the document until the update script has removed the spam comment, with the same 90s timeout
            assertThat(waitForSpamRemoval(store, docId, 90_000))
                    .as("GenAI ETL did not finish in time")
                    .isTrue();

            try (IDocumentSession session = store.openSession()) {
                BlogPost post = session.load(BlogPost.class, docId);
                assertThat(post).isNotNull();

                assertThat(post.getComments()).extracting(BlogComment::getId).doesNotContain("spam");
                assertThat(post.getComments()).extracting(BlogComment::getId).contains("legit");
            }
        }
    }

    private static boolean waitForSpamRemoval(IDocumentStore store, String docId, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            try (IDocumentSession session = store.openSession()) {
                BlogPost post = session.load(BlogPost.class, docId);
                if (post != null && post.getComments() != null) {
                    boolean hasSpam = false;
                    for (BlogComment comment : post.getComments()) {
                        if ("spam".equals(comment.getId())) {
                            hasSpam = true;
                            break;
                        }
                    }
                    if (!hasSpam) {
                        return true;
                    }
                }
            }
            Thread.sleep(500);
        }
        return false;
    }

    // PascalCase JSON names, so the documents match the C# test data and the transformation/update scripts
    public static class BlogComment {
        @JsonProperty("Id")
        private String id;
        @JsonProperty("Text")
        private String text;
        @JsonProperty("Author")
        private String author;

        public BlogComment() {
        }

        public BlogComment(String id, String text, String author) {
            this.id = id;
            this.text = text;
            this.author = author;
        }

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getText() {
            return text;
        }

        public void setText(String text) {
            this.text = text;
        }

        public String getAuthor() {
            return author;
        }

        public void setAuthor(String author) {
            this.author = author;
        }
    }

    public static class BlogPost {
        @JsonProperty("Title")
        private String title;
        @JsonProperty("Comments")
        private List<BlogComment> comments;

        public BlogPost() {
        }

        public BlogPost(String title, List<BlogComment> comments) {
            this.title = title;
            this.comments = comments;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public List<BlogComment> getComments() {
            return comments;
        }

        public void setComments(List<BlogComment> comments) {
            this.comments = comments;
        }
    }
}
