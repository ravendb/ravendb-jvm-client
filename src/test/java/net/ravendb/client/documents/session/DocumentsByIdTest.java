package net.ravendb.client.documents.session;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Port of the applicable parts of Node's CaseInsensitiveKeysMapTest onto the Java session's
 * case-insensitive identity map (DocumentsById).
 */
public class DocumentsByIdTest {

    private static DocumentInfo info(String id) {
        DocumentInfo info = new DocumentInfo();
        info.setId(id);
        return info;
    }

    @Test
    public void getValueIsCaseInsensitive() {
        DocumentsById map = new DocumentsById();
        DocumentInfo info = info("Users/1-A");
        map.add(info);

        assertThat(map.getValue("Users/1-A")).isSameAs(info);
        assertThat(map.getValue("users/1-a")).isSameAs(info);
        assertThat(map.getValue("USERS/1-A")).isSameAs(info);
    }

    @Test
    public void containsIsCaseInsensitive() {
        DocumentsById map = new DocumentsById();
        map.add(info("Key"));

        assertThat(map.getValue("Key")).isNotNull();
        assertThat(map.getValue("key")).isNotNull();
        assertThat(map.getValue("KEY")).isNotNull();
        assertThat(map.getValue("other")).isNull();
    }

    @Test
    public void removeIsCaseInsensitive() {
        DocumentsById map = new DocumentsById();
        map.add(info("Key"));
        assertThat(map.getCount()).isEqualTo(1);

        assertThat(map.remove("KEY")).isTrue();
        assertThat(map.getCount()).isZero();
        assertThat(map.getValue("key")).isNull();
    }

    @Test
    public void iterationPreservesOriginalKeyCasing() {
        DocumentsById map = new DocumentsById();
        map.add(info("Users/1-A"));
        map.add(info("Companies/2-B"));

        List<String> keys = new ArrayList<>();
        for (Map.Entry<String, DocumentInfo> entry : map) {
            keys.add(entry.getKey());
            assertThat(entry.getValue().getId()).isEqualTo(entry.getKey());
        }

        // Java's DocumentsById is a sorted TreeMap, so only casing (not insertion order) is comparable to Node
        assertThat(keys).containsExactlyInAnyOrder("Users/1-A", "Companies/2-B");
    }

    @Test
    public void countReflectsActualEntries() {
        DocumentsById map = new DocumentsById();
        map.add(info("a"));
        map.add(info("A"));
        map.add(info("b"));

        assertThat(map.getCount()).isEqualTo(2);
    }
}
