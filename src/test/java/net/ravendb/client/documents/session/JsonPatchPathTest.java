package net.ravendb.client.documents.session;

import net.ravendb.client.RemoteTestBase;
import net.ravendb.client.documents.IDocumentStore;
import net.ravendb.client.documents.commands.batches.CommandType;
import net.ravendb.client.documents.commands.batches.ICommandData;
import net.ravendb.client.documents.commands.batches.JsonPatchCommandData;
import net.ravendb.client.documents.commands.batches.JsonPatchDocument;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Node tests the JsonPatchPath helpers directly. In Java they are private to DocumentSession, so the same
 * cases are asserted through the session patch methods: an eligible path/key/value defers a JSON patch with the
 * expected pointer, anything else falls back to a JavaScript patch. Nothing is saved.
 */
public class JsonPatchPathTest extends RemoteTestBase {

    private static final String ID = "users/1";

    @Test
    public void tryBuildJsonPointerConvertsSupportedPaths() throws Exception {
        // path, pointer, endsWithIndex (an index target is a replace, a named member is an add)
        Object[][] valid = {
                {"name", "/name", false},
                {"address.city", "/address/city", false},
                {"tags[1]", "/tags/1", true},
                {"tags[0]", "/tags/0", true},
                {"stuff[0].key", "/stuff/0/key", false},
                {"matrix[1][2]", "/matrix/1/2", true},
                {"$weird_Name1.__x", "/$weird_Name1/__x", false}
        };

        try (IDocumentStore store = getDocumentStore()) {
            for (Object[] row : valid) {
                String path = (String) row[0];
                String pointer = (String) row[1];
                boolean endsWithIndex = (boolean) row[2];

                List<JsonPatchDocument.Operation> operations =
                        jsonPatchOperations(store, s -> s.advanced().patch(ID, path, "x"));

                assertThat(operations).as(path).hasSize(1);
                assertThat(operations.get(0).getOp()).as(path).isEqualTo(endsWithIndex ? "replace" : "add");
                assertThat(operations.get(0).getPath()).as(path).isEqualTo(pointer);
                assertThat(operations.get(0).getValue()).as(path).isEqualTo("x");
            }
        }
    }

    @Test
    public void tryBuildJsonPointerRejectsUnsupportedPaths() throws Exception {
        List<String> invalid = Arrays.asList(
                "", null, " ", "a b", "tags[i]", "tags[-1]", "tags[01]", "a['b']", "a[\"b\"]",
                "items[items.length-1]", "a..b", ".a", "a.", "a[1", "a]", "1abc", "a-b", "a.b()");

        try (IDocumentStore store = getDocumentStore()) {
            for (String path : invalid) {
                ICommandData command = singleDeferred(store, s -> s.advanced().patch(ID, path, "x"));
                assertThat(command.getType()).as(String.valueOf(path)).isEqualTo(CommandType.PATCH);
            }
        }
    }

    @Test
    public void escapeJsonPointerSegmentEscapesTildeAndSlashPerRfc6901() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            List<JsonPatchDocument.Operation> operations = jsonPatchOperations(store,
                    s -> s.advanced().patchObject(ID, "settings", (JavaScriptMap<String, String> map) -> map.put("a/b~c", "1").put("plain", "2")));

            assertThat(operations).extracting(JsonPatchDocument.Operation::getPath)
                    .containsExactly("/settings/a~1b~0c", "/settings/plain");
        }
    }

    @Test
    public void isValidJsonPointerSegmentRejectsEmptyAndWhitespaceOnlySegments() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            for (String key : Arrays.asList("", "   ")) {
                ICommandData command = singleDeferred(store,
                        s -> s.advanced().patchObject(ID, "settings", (JavaScriptMap<String, String> map) -> map.put(key, "v")));
                assertThat(command.getType()).as("'" + key + "'").isEqualTo(CommandType.PATCH);
            }

            for (String key : Arrays.asList("lang", "a b")) {
                List<JsonPatchDocument.Operation> operations = jsonPatchOperations(store,
                        s -> s.advanced().patchObject(ID, "settings", (JavaScriptMap<String, String> map) -> map.put(key, "v")));
                assertThat(operations).extracting(JsonPatchDocument.Operation::getPath)
                        .containsExactly("/settings/" + key);
            }

            // a null key never reaches the JSON pointer check: the map builder rejects it up front
            assertThatThrownBy(() -> new JavaScriptMap<String, String>(0, "settings").put(null, "v"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    public void canUseJsonPatchValueAcceptsNullAndJsonPrimitives() throws Exception {
        List<Object> values = Arrays.asList(null, "x", "", 0, 1.5, -3, true, false);

        try (IDocumentStore store = getDocumentStore()) {
            for (Object value : values) {
                ICommandData command = singleDeferred(store, s -> s.advanced().patch(ID, "name", value));
                assertThat(command.getType()).as(String.valueOf(value)).isEqualTo(CommandType.JSON_PATCH);
            }
        }
    }

    @Test
    public void canUseJsonPatchValueRejectsStructuredValues() throws Exception {
        List<Object> values = Arrays.asList(new Object(), Collections.singletonMap("a", 1),
                new ArrayList<>(), Collections.singletonList(1));

        try (IDocumentStore store = getDocumentStore()) {
            for (Object value : values) {
                ICommandData command = singleDeferred(store, s -> s.advanced().patch(ID, "name", value));
                assertThat(command.getType()).as(String.valueOf(value)).isEqualTo(CommandType.PATCH);
            }
        }
    }

    // C# ShouldUseJsonPatch treats every value type, including NaN/Infinity doubles, as JSON-patchable
    // (Node falls back to a JavaScript patch for non-finite numbers)
    @Test
    public void nonFiniteNumbersUseJsonPatch() throws Exception {
        try (IDocumentStore store = getDocumentStore()) {
            for (Object value : Arrays.asList(Double.NaN, Double.POSITIVE_INFINITY)) {
                ICommandData command = singleDeferred(store, s -> s.advanced().patch(ID, "name", value));
                assertThat(command.getType()).as(String.valueOf(value)).isEqualTo(CommandType.JSON_PATCH);
            }
        }
    }

    private static ICommandData singleDeferred(IDocumentStore store, Consumer<IDocumentSession> action) {
        try (IDocumentSession session = store.openSession()) {
            action.accept(session);
            List<ICommandData> deferred = ((InMemoryDocumentSessionOperations) session).deferredCommands;
            assertThat(deferred).hasSize(1);
            return deferred.get(0);
        }
    }

    private static List<JsonPatchDocument.Operation> jsonPatchOperations(IDocumentStore store, Consumer<IDocumentSession> action) {
        ICommandData command = singleDeferred(store, action);
        assertThat(command).isInstanceOf(JsonPatchCommandData.class);
        return ((JsonPatchCommandData) command).getJsonPatch().getOperations();
    }
}
