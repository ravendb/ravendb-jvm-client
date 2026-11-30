package net.ravendb.client.documents.session;

import com.fasterxml.jackson.databind.node.ObjectNode;
import net.ravendb.client.extensions.JsonExtensions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Ported from the Node client's IncludesUtilTest, with expectations aligned to the C# client
 * (Raven.Client IncludesUtil + BlittablePath), which is the behavioral reference.
 * Where Node differs from C#, the comment on the test says so.
 * Unit-level: no server needed.
 */
public class IncludesUtilTest {

    private static List<String> includedIds(String documentJson, String include) throws IOException {
        ObjectNode document = (ObjectNode) JsonExtensions.getDefaultMapper().readTree(documentJson);
        List<String> ids = new ArrayList<>();
        IncludesUtil.include(document, include, ids::add);
        return ids;
    }

    @Test
    public void includeWithPrefix() throws Exception {
        assertThat(includedIds("{\"customerId\":\"1\",\"number\":\"abc\"}", "customerId(customer/)"))
                .containsExactly("customer/1", "1");
    }

    @Test
    public void includeWithSuffix() throws Exception {
        assertThat(includedIds("{\"customerId\":\"1\",\"number\":\"abc\"}", "customerId[{0}/customer]"))
                .containsExactly("1/customer", "1");
    }

    // C# applies any prefix; Node only applies a prefix ending with the identity parts separator
    @Test
    public void includeWithPrefixNotEndingWithTheIdentityPartsSeparator() throws Exception {
        assertThat(includedIds("{\"customerId\":\"1\"}", "customerId(customer-)"))
                .containsExactly("customer-1", "1");
    }

    // C# accepts any suffix starting with '{', '0', '}' or '/'; Node requires '{0}' + separator
    @Test
    public void includeWithSuffixNotStartingWithTheValueAndTheIdentityPartsSeparator() throws Exception {
        String document = "{\"customerId\":\"1\"}";

        assertThat(includedIds(document, "customerId[{0}-customer]")).containsExactly("1-customer", "1");
        assertThat(includedIds(document, "customerId[{0}]")).containsExactly("1", "1");
        assertThat(includedIds(document, "customerId[/customer]")).containsExactly("/customer", "1");
    }

    @Test
    public void includeWithPrefixOfANumericId() throws Exception {
        assertThat(includedIds("{\"supplierId\":5}", "supplierId(suppliers/)"))
                .containsExactly("suppliers/5");
    }

    @Test
    public void includeNestedProperty() throws Exception {
        assertThat(includedIds("{\"address\":{\"id\":\"addresses/1\"}}", "address.id"))
                .containsExactly("addresses/1");
    }

    @Test
    public void includeOfAMissingPropertyYieldsNoIds() throws Exception {
        assertThat(includedIds("{\"address\":null}", "address.id")).isEmpty();
        assertThat(includedIds("{}", "address.id")).isEmpty();
    }

    // C# passes an empty string id through; Node skips it
    @Test
    public void includeOfAnEmptyIdYieldsTheEmptyId() throws Exception {
        assertThat(includedIds("{\"customerId\":\"\"}", "customerId")).containsExactly("");
    }

    // C# ExecuteInternal recurses with the array index instead of the item, so a top-level array
    // token never resolves to ids (only flattened '[].' paths do); Node returns the array items
    @Test
    public void includeArrayOfIdsYieldsNoIds() throws Exception {
        assertThat(includedIds("{\"supplierIds\":[\"suppliers/1\",\"suppliers/2\"]}", "supplierIds")).isEmpty();
        assertThat(includedIds("{\"supplierIds\":[[\"suppliers/1\"],\"suppliers/2\"]}", "supplierIds")).isEmpty();
    }

    // same C# array handling one level down: the selected 'products' token is an array
    @Test
    public void includePropertyOfArrayItemsThatIsAnArrayYieldsNoIds() throws Exception {
        assertThat(includedIds("{\"lines\":[{\"products\":[\"products/1\",[\"products/2\"]]}]}", "lines[].products"))
                .isEmpty();
    }

    @Test
    public void includePropertyOfArrayItems() throws Exception {
        assertThat(includedIds("{\"lines\":[{\"product\":\"products/1\"},{\"product\":\"products/2\"}]}", "lines[].product"))
                .containsExactly("products/1", "products/2");
    }

    @Test
    public void includePropertyOfNestedArrayItems() throws Exception {
        String document = "{\"orders\":["
                + "{\"lines\":[{\"product\":\"products/1\"},{\"product\":\"products/2\"}]},"
                + "{\"lines\":[{\"product\":\"products/3\"}]}"
                + "]}";

        assertThat(includedIds(document, "orders[].lines[].product"))
                .containsExactly("products/1", "products/2", "products/3");
    }

    @Test
    public void includePropertyOfDictionaryValues() throws Exception {
        assertThat(includedIds("{\"lines\":{\"first\":{\"product\":\"products/1\"},\"second\":{\"product\":\"products/2\"}}}", "lines[].product"))
                .containsExactly("products/1", "products/2");
    }

    // C# yields non-object dictionary values as tokens; Node skips them
    @Test
    public void includePropertyOfDictionaryValuesYieldsNonObjectValues() throws Exception {
        assertThat(includedIds("{\"lines\":{\"first\":{\"product\":\"products/1\"},\"second\":\"products/2\"}}", "lines[].product"))
                .containsExactly("products/1", "products/2");
    }

    @Test
    public void includePropertyOfDictionaryValuesSkipsArrays() throws Exception {
        assertThat(includedIds("{\"lines\":{\"first\":{\"product\":[\"products/1\"]},\"second\":{\"product\":\"products/2\"}}}", "lines[].product"))
                .containsExactly("products/2");
    }

    // C# recurses into dictionary values with the rest of the path; Node stops there
    @Test
    public void includeCollectionPathBelowDictionaryValues() throws Exception {
        assertThat(includedIds("{\"lines\":{\"first\":{\"parts\":[{\"product\":\"products/1\"}]}}}", "lines[].parts[].product"))
                .containsExactly("products/1");
    }

    // C# BlittablePath supports numeric indexers and '\' escapes; Node resolves none of these
    @Test
    public void includePathWithIndexersAndEscapes() throws Exception {
        String lines = "{\"lines\":[{\"product\":\"products/1\"},{\"product\":\"products/2\"}]}";

        assertThat(includedIds(lines, "lines[1].product")).containsExactly("products/2");
        assertThat(includedIds(lines, "lines.count")).isEmpty(); // resolves to an int count, which is not an id
        assertThat(includedIds("{\"address.id\":\"addresses/1\"}", "address\\.id")).containsExactly("addresses/1");
        assertThatThrownBy(() -> includedIds(lines, "lines[x].product"))
                .hasMessageContaining("Unexpected character while parsing path indexer: x");
    }
}
