package net.ravendb.client.documents.queries.highlighting;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// Node port: test/Documents/Queries/HighlightingsTest.ts
public class HighlightingsTest {

    @Test
    public void resultIndentsReturnsDocumentKeys() {
        Highlightings h = new Highlightings("body");

        Map<String, String[]> body = new HashMap<>();
        body.put("users/1-A", new String[]{"<b>match</b> in first doc"});
        body.put("users/2-A", new String[]{"<b>match</b> in second doc"});
        Map<String, Map<String, String[]>> response = new HashMap<>();
        response.put("body", body);

        h.update(response);

        assertThat(h.getResultIndents()).containsExactlyInAnyOrder("users/1-A", "users/2-A");
    }

    @Test
    public void getFragmentsReturnsFragments() {
        Highlightings h = new Highlightings("body");

        Map<String, String[]> body = new HashMap<>();
        body.put("users/1-A", new String[]{"fragment1", "fragment2"});
        Map<String, Map<String, String[]>> response = new HashMap<>();
        response.put("body", body);

        h.update(response);

        String[] fragments = h.getFragments("users/1-A");
        assertThat(fragments).hasSize(2);
        assertThat(fragments[0]).isEqualTo("fragment1");
    }
}
