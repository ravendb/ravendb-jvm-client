package net.ravendb.client.documents;

import net.ravendb.client.documents.conventions.DocumentConventions;
import net.ravendb.client.documents.operations.AI.AddGenAiOperation;
import net.ravendb.client.documents.operations.AI.GenAiConfiguration;
import net.ravendb.client.http.ServerNode;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Port of the Node.js StartingPointChangeVectorTest.
 * The URL-encoding cases go through the real AddGenAiOperation request URL instead of a bare encodeURIComponent call.
 */
public class StartingPointChangeVectorTest {

    @Test
    public void shouldHaveDoNotChangeConstant() {
        assertThat(StartingPointChangeVector.DoNotChange).isNotNull();
        assertThat(StartingPointChangeVector.DoNotChange.getValue()).isEqualTo("DoNotChange");
    }

    @Test
    public void shouldHaveLastDocumentConstant() {
        assertThat(StartingPointChangeVector.LastDocument).isNotNull();
        assertThat(StartingPointChangeVector.LastDocument.getValue()).isEqualTo("LastDocument");
    }

    @Test
    public void shouldHaveBeginningOfTimeConstant() {
        assertThat(StartingPointChangeVector.BeginningOfTime).isNotNull();
        assertThat(StartingPointChangeVector.BeginningOfTime.getValue()).isEqualTo("BeginningOfTime");
    }

    @Test
    public void constantsShouldBeTheSameInstanceWhenAccessedMultipleTimes() {
        StartingPointChangeVector doNotChange1 = StartingPointChangeVector.DoNotChange;
        StartingPointChangeVector doNotChange2 = StartingPointChangeVector.DoNotChange;
        assertThat(doNotChange1).isSameAs(doNotChange2);
    }

    @Test
    public void shouldCreateInstanceWithCustomChangeVector() {
        String customVector = "A:123-ABC";
        StartingPointChangeVector instance = StartingPointChangeVector.from(customVector);

        assertThat(instance).isNotNull();
        assertThat(instance.getValue()).isEqualTo(customVector);
    }

    @Test
    public void shouldCreateDifferentInstancesForDifferentValues() {
        StartingPointChangeVector instance1 = StartingPointChangeVector.from("A:123-ABC");
        StartingPointChangeVector instance2 = StartingPointChangeVector.from("B:456-DEF");

        assertThat(instance1).isNotSameAs(instance2);
        assertThat(instance1.getValue()).isNotEqualTo(instance2.getValue());
    }

    @Test
    public void shouldHandleEmptyString() {
        assertThat(StartingPointChangeVector.from("").getValue()).isEqualTo("");
    }

    @Test
    public void shouldHandleComplexChangeVectors() {
        String complexVector = "A:123-ABC, B:456-DEF, C:789-GHI";
        assertThat(StartingPointChangeVector.from(complexVector).getValue()).isEqualTo(complexVector);
    }

    @Test
    public void shouldBeUsableInUrlEncoding() throws Exception {
        assertThat(addGenAiRequestUrl(StartingPointChangeVector.LastDocument))
                .endsWith("/databases/db1/admin/etl?changeVector=LastDocument");
    }

    @Test
    public void shouldHandleSpecialCharactersInCustomVectors() throws Exception {
        String url = addGenAiRequestUrl(StartingPointChangeVector.from("A:123-ABC, B:456-DEF"));
        String query = url.substring(url.indexOf("changeVector=") + "changeVector=".length());

        assertThat(query).contains("%");
        assertThat(query).doesNotContain(" ");
        assertThat(query).doesNotContain(",");
    }

    @Test
    public void predefinedConstantsShouldMatchExpectedStringLiterals() {
        assertThat(StartingPointChangeVector.DoNotChange.getValue()).isEqualTo("DoNotChange");
        assertThat(StartingPointChangeVector.LastDocument.getValue()).isEqualTo("LastDocument");
        assertThat(StartingPointChangeVector.BeginningOfTime.getValue()).isEqualTo("BeginningOfTime");
    }

    private static String addGenAiRequestUrl(StartingPointChangeVector startingPoint) throws Exception {
        ServerNode node = new ServerNode();
        node.setUrl("http://localhost:8080");
        node.setDatabase("db1");

        HttpUriRequestBase request = new AddGenAiOperation(new GenAiConfiguration(), startingPoint)
                .getCommand(new DocumentConventions())
                .createRequest(node);

        return request.getUri().toString();
    }
}
