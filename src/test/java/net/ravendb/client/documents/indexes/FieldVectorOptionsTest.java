package net.ravendb.client.documents.indexes;

import net.ravendb.client.documents.queries.vectorSearch.VectorEmbeddingType;
import net.ravendb.client.extensions.JsonExtensions;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Node port: test/Documents/Queries/VectorSearchOptionsTest.ts (VectorOptions.fromJson)
// Java maps the server JSON (C# VectorOptions) with Jackson instead of a hand-written fromJson.
public class FieldVectorOptionsTest {

    @Test
    public void mapsDimensionsNumberOfEdgesAndNumberOfCandidatesFromJson() throws Exception {
        String json = "{"
                + "\"SourceEmbeddingType\":\"Single\","
                + "\"DestinationEmbeddingType\":\"Int8\","
                + "\"Dimensions\":128,"
                + "\"NumberOfEdges\":16,"
                + "\"NumberOfCandidatesForIndexing\":200"
                + "}";

        FieldVectorOptions result = JsonExtensions.getDefaultMapper().readValue(json, FieldVectorOptions.class);

        assertThat(result.getSourceEmbeddingType()).isEqualTo(VectorEmbeddingType.SINGLE);
        assertThat(result.getDestinationEmbeddingType()).isEqualTo(VectorEmbeddingType.INT8);
        assertThat(result.getDimensions()).isEqualTo(128);
        assertThat(result.getNumberOfEdges()).isEqualTo(16);
        assertThat(result.getNumberOfCandidatesForIndexing()).isEqualTo(200);
    }

    @Test
    public void registeringSameVectorFieldTwiceThrows() {
        // mirrors C# AbstractGenericIndexCreationTask.Vector -> VectorIndexesStrings.Add
        assertThatThrownBy(DuplicateVectorIndex::new)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("An item with the same key has already been added. Key: vector");
    }

    public static class DuplicateVectorIndex extends AbstractIndexCreationTask {
        public DuplicateVectorIndex() {
            map = "from doc in docs.Documents select new { vector = CreateVector(doc.text) }";
            vector("vector", f -> f.sourceEmbedding(VectorEmbeddingType.TEXT));
            vector("vector", f -> f.sourceEmbedding(VectorEmbeddingType.TEXT));
        }
    }
}
