package net.ravendb.client.documents.operations.AI;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Port of the Node.js AiTaskIdentifierHelperTest (generateIdentifier part).
 * The Java client has no AiTaskIdentifierHelper; identifier generation lives on GenAiConfiguration#generateIdentifier().
 */
public class AiTaskIdentifierHelperTest {

    private static String generate(String name) {
        GenAiConfiguration config = new GenAiConfiguration();
        config.setName(name);
        return config.generateIdentifier();
    }

    @Test
    public void shouldGenerateValidIdentifiersFromSimpleStrings() {
        assertThat(generate("MyTask")).isEqualTo("mytask");
        assertThat(generate("Product Enricher")).isEqualTo("product-enricher");
        assertThat(generate("TASK_123")).isEqualTo("task-123");
        assertThat(generate("Task@Name")).isEqualTo("task-name");
    }

    @Test
    public void shouldConvertUppercaseToLowercase() {
        assertThat(generate("UPPERCASE")).isEqualTo("uppercase");
    }

    @Test
    public void shouldReplaceInvalidCharactersWithHyphens() {
        assertThat(generate("task@name#test")).isEqualTo("task-name-test");
    }

    @Test
    public void shouldRemoveConsecutiveHyphens() {
        assertThat(generate("task___name")).isEqualTo("task-name");
    }

    @Test
    public void shouldTrimTrailingHyphens() {
        assertThat(generate("task-name@@@")).isEqualTo("task-name");
    }

    // C# AiTaskIdentifierHelper.GenerateIdentifier: blank input -> null (Node returns a default identifier instead)
    @Test
    public void shouldReturnNullForEmptyInput() {
        assertThat(generate("")).isNull();
    }

    @Test
    public void shouldReturnNullForWhitespaceOnlyInput() {
        assertThat(generate("   ")).isNull();
    }

    // C#: nothing usable left -> "AiConnectionStringIdentifier" (Node throws instead)
    @Test
    public void shouldReturnDefaultIdentifierForInputWithOnlyInvalidCharacters() {
        assertThat(generate("@@@###$$$")).isEqualTo("AiConnectionStringIdentifier");
    }

    @Test
    public void shouldReturnDefaultIdentifierForInputWithoutAsciiLettersOrDigits() {
        assertThat(generate("日本語")).isEqualTo("AiConnectionStringIdentifier");
    }

    @Test
    public void shouldHandleMultipleSpaces() {
        assertThat(generate("task    name    test")).isEqualTo("task-name-test");
    }

    @Test
    public void shouldPreserveNumbers() {
        assertThat(generate("task123name456")).isEqualTo("task123name456");
    }
}
