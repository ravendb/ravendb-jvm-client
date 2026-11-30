package net.ravendb.client.documents.queries;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.common.collect.Sets;
import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.CloseableIterator;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.commands.StreamResult;
import net.ravendb.client.documents.indexes.AbstractJavaScriptIndexCreationTask;
import net.ravendb.client.documents.session.IDocumentQuery;
import net.ravendb.client.documents.session.IDocumentSession;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

// Node port: test/Documents/Queries/IDocumentQueryCustomizationMethodsTest.ts
public class DocumentQueryCustomizationMethodsTest extends RemoteTestBase {

    public static class BlogPost {
        private String id;
        private String title;
        private String body;
        private List<String> tags;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getBody() {
            return body;
        }

        public void setBody(String body) {
            this.body = body;
        }

        public List<String> getTags() {
            return tags;
        }

        public void setTags(List<String> tags) {
            this.tags = tags;
        }
    }

    public static class BlogPosts_ByTag extends AbstractJavaScriptIndexCreationTask {
        public BlogPosts_ByTag() {
            setMaps(Sets.newHashSet("map('BlogPosts', function (b) { return b.tags.map(function (item) { return { tag: item }; }); })"));
        }
    }

    private static BlogPost newPost() {
        BlogPost post = new BlogPost();
        post.setBody("postBody");
        post.setTitle("postTitle");
        post.setTags(Arrays.asList("Oren", "Danielle"));
        return post;
    }

    @Test
    public void beforeQueryExecuted() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            new BlogPosts_ByTag().execute(store);

            try (IDocumentSession session = store.openSession()) {
                session.store(newPost());
                session.saveChanges();

                waitForIndexing(store);

                List<BlogPost> results = session.query(BlogPost.class, BlogPosts_ByTag.class)
                        .addBeforeQueryExecutedListener(q -> q.setSkipDuplicateChecking(true))
                        .toList();

                assertThat(results).hasSize(2);
            }
        }
    }

    @Test
    public void afterQueryExecuted() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                AtomicInteger counter = new AtomicInteger();

                List<BlogPost> results = session.query(BlogPost.class, Query.collection("blogPosts"))
                        .addAfterQueryExecutedListener(r -> counter.incrementAndGet())
                        .toList();

                assertThat(results).isEmpty();
                assertThat(counter.get()).isEqualTo(1);
            }
        }
    }

    @Test
    public void afterStreamExecutedIsRaisedForEveryStreamedResult() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                for (int i = 0; i < 3; i++) {
                    BlogPost post = new BlogPost();
                    post.setTitle("postTitle_" + i);
                    session.store(post);
                }
                session.saveChanges();

                List<ObjectNode> streamedResults = new ArrayList<>();
                IDocumentQuery<BlogPost> query = session.query(BlogPost.class)
                        .addAfterStreamExecutedListener(streamedResults::add);

                List<String> titles = new ArrayList<>();
                try (CloseableIterator<StreamResult<BlogPost>> stream = session.advanced().stream(query)) {
                    while (stream.hasNext()) {
                        titles.add(stream.next().getDocument().getTitle());
                    }
                }

                assertThat(titles).hasSize(3);
                assertThat(streamedResults).hasSize(3);
                assertThat(streamedResults.stream().map(x -> x.get("title").asText()).collect(Collectors.toList()))
                        .containsExactlyInAnyOrderElementsOf(titles);
                for (ObjectNode result : streamedResults) {
                    assertThat(result.get("@metadata")).isNotNull();
                }
            }
        }
    }

    @Test
    public void noCaching() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                session.store(newPost());
                session.saveChanges();

                AtomicInteger responseCode = new AtomicInteger();
                session.advanced().getRequestExecutor().addOnSucceedRequestListener(
                        (sender, event) -> responseCode.set(event.getResponse().getCode()));

                session.query(BlogPost.class, Query.collection("blogPosts")).toList();
                assertThat(responseCode.get()).isEqualTo(200);

                session.query(BlogPost.class, Query.collection("blogPosts")).toList();
                assertThat(responseCode.get()).isEqualTo(304); // Not modified

                session.query(BlogPost.class, Query.collection("blogPosts")).noCaching().toList();
                assertThat(responseCode.get()).isEqualTo(200);
            }
        }
    }

    @Test
    public void noTracking() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            String id;
            try (IDocumentSession session1 = store.openSession()) {
                BlogPost post = newPost();
                session1.store(post);
                session1.saveChanges();

                id = post.getId();
                assertThat(id).isEqualToIgnoringCase("BlogPosts/1-A");
                assertThat(session1.advanced().isLoaded(id)).isTrue();
            }

            try (IDocumentSession session2 = store.openSession()) {
                List<BlogPost> posts = session2.query(BlogPost.class).noTracking().toList();

                assertThat(posts).hasSize(1);
                assertThat(session2.advanced().isLoaded(id)).isFalse();
            }

            try (IDocumentSession session3 = store.openSession()) {
                List<BlogPost> posts = session3.query(BlogPost.class).toList();

                assertThat(posts).hasSize(1);
                assertThat(session3.advanced().isLoaded(id)).isTrue();
            }
        }
    }
}
