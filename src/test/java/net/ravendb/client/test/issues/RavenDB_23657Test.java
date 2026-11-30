package net.ravendb.client.test.issues;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.RavenVector;
import net.ravendb.client.documents.operations.indexes.DeleteIndexOperation;
import net.ravendb.client.documents.queries.vectorSearch.VectorEmbeddingType;
import net.ravendb.client.documents.queries.vectorSearch.VectorQuantizer;
import net.ravendb.client.documents.session.IDocumentSession;
import net.ravendb.client.documents.session.QueryStatistics;
import net.ravendb.client.infrastructure.EnableOnServer;
import net.ravendb.client.primitives.Reference;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@EnableOnServer(thresholdVersion = "7.0")
public class RavenDB_23657Test extends RemoteTestBase {

    @Test
    public void canCreateAutoIndexFromListOfRavenVector() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                session.store(createDocument());
                session.saveChanges();

                // Int8
                Reference<QueryStatistics> statistics = new Reference<>();
                List<Document> results = session.query(Document.class)
                        .statistics(statistics)
                        .waitForNonStaleResults()
                        .vectorSearch(f -> f.withEmbedding("tagsEmbeddedAsInt8", VectorEmbeddingType.INT8),
                                v -> v.byEmbedding(new RavenVector<>(toBytes(VectorQuantizer.toInt8(new float[]{1, 2})))))
                        .toList();
                assertThat(results).hasSize(1);

                store.maintenance().send(new DeleteIndexOperation(statistics.value.getIndexName()));

                // Floats
                results = session.query(Document.class)
                        .statistics(statistics)
                        .waitForNonStaleResults()
                        .vectorSearch(f -> f.withEmbedding("tagsEmbeddedAsSingle"),
                                v -> v.byEmbedding(new RavenVector<>(new Float[]{.1f, .2f})))
                        .toList();
                assertThat(results).hasSize(1);

                store.maintenance().send(new DeleteIndexOperation(statistics.value.getIndexName()));

                // Int1
                results = session.query(Document.class)
                        .statistics(statistics)
                        .waitForNonStaleResults()
                        .vectorSearch(f -> f.withEmbedding("tagsEmbeddedAsBinary", VectorEmbeddingType.BINARY),
                                v -> v.byEmbedding(new RavenVector<>(toIntegers(VectorQuantizer.toInt1(new float[]{0.1f, 0.2f, -1f, 0, 1, 0, 0})))))
                        .toList();
                assertThat(results).hasSize(1);
            }
        }
    }

    @Test
    public void canIndexRavenVectorOfInt32AsSingle() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            try (IDocumentSession session = store.openSession()) {
                session.store(createDocument());
                session.saveChanges();

                List<Document> results = session.query(Document.class)
                        .waitForNonStaleResults()
                        .vectorSearch(f -> f.withEmbedding("tagsEmbeddedAsInt"),
                                v -> v.byEmbedding(new RavenVector<>(new Integer[]{1, 2, 3})))
                        .toList();
                assertThat(results).hasSize(1);
            }
        }
    }

    @Test
    public void canLoadListOfRavenVector() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            Document document = createDocument();

            try (IDocumentSession session = store.openSession()) {
                session.store(document, "documents/1");
                session.saveChanges();
            }

            try (IDocumentSession session = store.openSession()) {
                Document loaded = session.load(Document.class, "documents/1");

                assertEmbeddings(loaded.getTagsEmbeddedAsInt8(), document.getTagsEmbeddedAsInt8());
                assertEmbeddings(loaded.getTagsEmbeddedAsSingle(), document.getTagsEmbeddedAsSingle());
                assertEmbeddings(loaded.getTagsEmbeddedAsBinary(), document.getTagsEmbeddedAsBinary());
                assertEmbeddings(loaded.getTagsEmbeddedAsInt(), document.getTagsEmbeddedAsInt());

                assertThat(loaded.getTagsEmbeddedAsSingle().get(0).getEmbedding())
                        .isInstanceOf(Float[].class);

                // loading must not mark the entity as changed
                assertThat(session.advanced().hasChanges()).isFalse();
            }
        }
    }

    @Test
    public void ravenVectorCanBeCreatedFromCollection() {
        RavenVector<Float> vector = new RavenVector<>(Arrays.asList(.1f, .2f));

        assertThat(vector.getEmbedding())
                .isInstanceOf(Float[].class)
                .containsExactly(.1f, .2f);
    }

    private static <T extends Number> void assertEmbeddings(List<RavenVector<T>> actual, List<RavenVector<T>> expected) {
        assertThat(actual).hasSameSizeAs(expected);
        for (int i = 0; i < expected.size(); i++) {
            assertThat(actual.get(i).getEmbedding()).containsExactly(expected.get(i).getEmbedding());
        }
    }

    private static Byte[] toBytes(int[] values) {
        Byte[] result = new Byte[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = (byte) values[i];
        }
        return result;
    }

    private static Integer[] toIntegers(int[] values) {
        return Arrays.stream(values).boxed().toArray(Integer[]::new);
    }

    private static Document createDocument() {
        Document document = new Document();

        // C# RavenVector<byte> (unsigned) - Java has no unsigned byte, Integer holds the 0..255 values
        document.setTagsEmbeddedAsBinary(new ArrayList<>(Arrays.asList(
                new RavenVector<>(toIntegers(VectorQuantizer.toInt1(new float[]{0.1f, 0.2f, -1f, 0, 1, 0, 0}))),
                new RavenVector<>(toIntegers(VectorQuantizer.toInt1(new float[]{-0.1f, 0.2f, -1f, 0, -1, 0, 0})))
        )));

        // C# RavenVector<sbyte>
        document.setTagsEmbeddedAsInt8(new ArrayList<>(Arrays.asList(
                new RavenVector<>(toBytes(VectorQuantizer.toInt8(new float[]{1, 2}))),
                new RavenVector<>(toBytes(VectorQuantizer.toInt8(new float[]{3, 4})))
        )));

        document.setTagsEmbeddedAsSingle(new ArrayList<>(Arrays.asList(
                new RavenVector<>(new Float[]{.1f, .2f}),
                new RavenVector<>(new Float[]{-.1f, -.2f})
        )));

        document.setTagsEmbeddedAsInt(new ArrayList<>(Arrays.asList(
                new RavenVector<>(new Integer[]{1, 2, 3}),
                new RavenVector<>(new Integer[]{-1, -2, -3})
        )));

        return document;
    }

    public static class Document {
        private String id;
        private List<RavenVector<Byte>> tagsEmbeddedAsInt8;
        private List<RavenVector<Float>> tagsEmbeddedAsSingle;
        private List<RavenVector<Integer>> tagsEmbeddedAsBinary;
        private List<RavenVector<Integer>> tagsEmbeddedAsInt;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public List<RavenVector<Byte>> getTagsEmbeddedAsInt8() {
            return tagsEmbeddedAsInt8;
        }

        public void setTagsEmbeddedAsInt8(List<RavenVector<Byte>> tagsEmbeddedAsInt8) {
            this.tagsEmbeddedAsInt8 = tagsEmbeddedAsInt8;
        }

        public List<RavenVector<Float>> getTagsEmbeddedAsSingle() {
            return tagsEmbeddedAsSingle;
        }

        public void setTagsEmbeddedAsSingle(List<RavenVector<Float>> tagsEmbeddedAsSingle) {
            this.tagsEmbeddedAsSingle = tagsEmbeddedAsSingle;
        }

        public List<RavenVector<Integer>> getTagsEmbeddedAsBinary() {
            return tagsEmbeddedAsBinary;
        }

        public void setTagsEmbeddedAsBinary(List<RavenVector<Integer>> tagsEmbeddedAsBinary) {
            this.tagsEmbeddedAsBinary = tagsEmbeddedAsBinary;
        }

        public List<RavenVector<Integer>> getTagsEmbeddedAsInt() {
            return tagsEmbeddedAsInt;
        }

        public void setTagsEmbeddedAsInt(List<RavenVector<Integer>> tagsEmbeddedAsInt) {
            this.tagsEmbeddedAsInt = tagsEmbeddedAsInt;
        }
    }
}
