package net.ravendb.client.documents.session.tokens;

import net.ravendb.client.Constants;
import net.ravendb.client.documents.queries.vectorSearch.VectorEmbeddingType;
import net.ravendb.client.util.VectorSearchUtil;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// Node port: test/Documents/Session/Tokens/WhereTokenAliasTest.ts
public class WhereTokenAliasTest {

    private static String write(QueryToken token) {
        StringBuilder writer = new StringBuilder();
        token.writeTo(writer);
        return writer.toString();
    }

    @Test
    public void prefixesFieldNameOnce() {
        WhereToken token = WhereToken.create(WhereOperator.EQUALS, "Name", "p0");

        // Like C#, Java returns a new token (Node mutates and returns the same instance)
        WhereToken aliased = token.addAlias("u");

        assertThat(aliased.getFieldName()).isEqualTo("u.Name");
        assertThat(write(aliased)).isEqualTo("u.Name = $p0");
        assertThat(token.getFieldName()).isEqualTo("Name");
    }

    @Test
    public void leavesIdUntouched() {
        WhereToken token = WhereToken.create(WhereOperator.EQUALS, Constants.Documents.Indexing.Fields.DOCUMENT_ID_FIELD_NAME, "p0");

        WhereToken aliased = token.addAlias("u");

        assertThat(aliased).isSameAs(token);
        assertThat(token.getFieldName()).isEqualTo(Constants.Documents.Indexing.Fields.DOCUMENT_ID_FIELD_NAME);
    }

    @Test
    public void vectorSearchTokenKeepsVectorSearchShapeAfterAliasing() {
        VectorSearchToken token = new VectorSearchToken("Embedding", "p0",
                VectorEmbeddingType.SINGLE, VectorEmbeddingType.SINGLE, null, null, false, false, null, null);

        WhereToken aliased = token.addAlias("o");

        assertThat(aliased).isInstanceOf(VectorSearchToken.class);
        assertThat(write(aliased)).isEqualTo("vector.search(o.Embedding, $p0)");
    }

    @Test
    public void vectorSearchTokenKeepsQuantizationExactAndSimilarityAfterAliasing() {
        VectorSearchToken token = new VectorSearchToken("Description", "p1",
                VectorEmbeddingType.TEXT, VectorEmbeddingType.INT8, 0.75f, 20, true, false, null, null);

        WhereToken aliased = token.addAlias("o");

        String methodName = VectorSearchUtil.vectorSearchConfigurationToMethodName(VectorEmbeddingType.TEXT, VectorEmbeddingType.INT8);
        assertThat(write(aliased)).isEqualTo("exact(vector.search(" + methodName + "(o.Description), $p1, 0.75, 20))");
    }

    @Test
    public void vectorSearchOnIdIsNotAliased() {
        VectorSearchToken token = new VectorSearchToken(Constants.Documents.Indexing.Fields.DOCUMENT_ID_FIELD_NAME, "p0",
                VectorEmbeddingType.SINGLE, VectorEmbeddingType.SINGLE, null, null, false, true, null, null);

        WhereToken aliased = token.addAlias("o");

        assertThat(write(aliased)).isEqualTo("vector.search(" + Constants.Documents.Indexing.Fields.DOCUMENT_ID_FIELD_NAME
                + ", " + VectorSearchToken.EMBEDDING_FOR_DOCUMENT + "($p0))");
    }

    @Test
    public void moreLikeThisTokenIsNotAliased() {
        MoreLikeThisToken token = new MoreLikeThisToken();
        token.documentParameterName = "p0";

        WhereToken aliased = token.addAlias("o");

        assertThat(aliased).isSameAs(token);
        assertThat(write(token)).isEqualTo("moreLikeThis($p0)");
    }
}
