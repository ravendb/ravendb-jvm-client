package net.ravendb.client.documents.session.tokens;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// Node port: test/Documents/Session/Tokens/MoreLikeThisTokenTest.ts
public class MoreLikeThisTokenTest {

    private static String write(MoreLikeThisToken token) {
        StringBuilder writer = new StringBuilder();
        token.writeTo(writer);
        return writer.toString();
    }

    @Test
    public void writesMoreLikeThisTrueWhenWhereTokensIsEmpty() {
        MoreLikeThisToken token = new MoreLikeThisToken();

        assertThat(write(token)).isEqualTo("moreLikeThis(true)");
    }

    @Test
    public void writesMoreLikeThisTrueWithOptionsWhenWhereTokensIsEmpty() {
        MoreLikeThisToken token = new MoreLikeThisToken();
        token.optionsParameterName = "p0";

        assertThat(write(token)).isEqualTo("moreLikeThis(true, $p0)");
    }

    @Test
    public void writesDocumentParameterWhenSet() {
        MoreLikeThisToken token = new MoreLikeThisToken();
        token.documentParameterName = "p0";

        assertThat(write(token)).isEqualTo("moreLikeThis($p0)");
    }
}
