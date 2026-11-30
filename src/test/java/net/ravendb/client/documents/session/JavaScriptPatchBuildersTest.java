package net.ravendb.client.documents.session;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class JavaScriptPatchBuildersTest {

    private static List<String> lines(String script) {
        return Arrays.asList(script.split("\\r\\n|\\r|\\n", -1));
    }

    @Test
    public void javaScriptArrayRecordsAddAndRemoveAtInCallOrderAndKeepsTheScript() {
        JavaScriptArray<String> array = new JavaScriptArray<>(3, "tags");

        array.add("b", "c").removeAt(0).add("d");

        List<JavaScriptArray.Operation> operations = array.getOperations();
        assertThat(operations).hasSize(3);

        assertThat(operations.get(0).isAdd()).isTrue();
        assertThat(operations.get(0).getValuesToAdd()).isEqualTo(Arrays.asList("b", "c"));

        assertThat(operations.get(1).isAdd()).isFalse();
        assertThat(operations.get(1).getIndexToRemove()).isEqualTo(0);

        assertThat(operations.get(2).isAdd()).isTrue();
        assertThat(operations.get(2).getValuesToAdd()).isEqualTo(Collections.singletonList("d"));

        // Node joins the lines with "\n", Java with "\r"; both are JavaScript line terminators
        assertThat(lines(array.getScript())).containsExactly(
                "this.tags.push(args.val_0_3,args.val_1_3);",
                "this.tags.splice(args.val_2_3, 1);",
                "this.tags.push(args.val_3_3);");

        Map<String, Object> expectedParameters = new HashMap<>();
        expectedParameters.put("val_0_3", "b");
        expectedParameters.put("val_1_3", "c");
        expectedParameters.put("val_2_3", 0);
        expectedParameters.put("val_3_3", "d");
        assertThat(array.getParameters()).isEqualTo(expectedParameters);
    }

    @Test
    public void javaScriptMapRecordsPutAndRemoveInCallOrderAndKeepsTheScript() {
        JavaScriptMap<String, String> map = new JavaScriptMap<>(2, "settings");

        map.put("lang", "en").remove("theme");

        List<JavaScriptMap.Operation> operations = map.getOperations();
        assertThat(operations).hasSize(2);

        assertThat(operations.get(0).isRemove()).isFalse();
        assertThat(operations.get(0).getKey()).isEqualTo("lang");
        assertThat(operations.get(0).getValue()).isEqualTo("en");

        assertThat(operations.get(1).isRemove()).isTrue();
        assertThat(operations.get(1).getKey()).isEqualTo("theme");
        assertThat(operations.get(1).getValue()).isNull();

        assertThat(map.getScript()).startsWith("this.settings[\"lang\"] = args.val_0_2;");
        assertThat(map.getScript()).endsWith("delete this.settings[\"theme\"];");
        assertThat(map.getParameters()).isEqualTo(Collections.singletonMap("val_0_2", "en"));
    }

    @Test
    public void javaScriptMapQuotesKeysSoWhitespaceDotsAndQuotesAreValidJavaScript() {
        JavaScriptMap<String, String> map = new JavaScriptMap<>(0, "settings");

        map.put("a b", "x").put("with.dot", "y").remove("quo\"te");

        assertThat(lines(map.getScript())).containsExactly(
                "this.settings[\"a b\"] = args.val_0_0;",
                "this.settings[\"with.dot\"] = args.val_1_0;",
                "delete this.settings[\"quo\\\"te\"];");
    }
}
