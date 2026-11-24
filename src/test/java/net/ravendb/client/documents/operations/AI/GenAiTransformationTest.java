package net.ravendb.client.documents.operations.AI;

import net.ravendb.client.primitives.Reference;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Port of the Node.js GenAiTransformationTest.
 * Node's validateScript() returns the error (or null); Java's validateScript(Reference) returns a boolean and fills the error.
 */
public class GenAiTransformationTest {

    private static String validate(String script) {
        GenAiTransformation transformation = new GenAiTransformation();
        transformation.setScript(script);
        Reference<String> error = new Reference<>();
        boolean valid = transformation.validateScript(error);
        if (valid) {
            assertThat(error.value).isNullOrEmpty();
            return null;
        }
        assertThat(error.value).isNotEmpty();
        return error.value;
    }

    @Test
    public void shouldAcceptValidScriptWithAiGenContext() {
        String error = validate("\n" +
                "                loadToGenAi('Products', {\n" +
                "                    Name: this.Name,\n" +
                "                    Category: this.Category\n" +
                "                });\n" +
                "                ai.genContext(ctx);\n");
        assertThat(error).isNull();
    }

    @Test
    public void shouldAcceptScriptWithAiGenContextCall() {
        assertThat(validate("ai.genContext({ data: 'test' });")).isNull();
    }

    @Test
    public void shouldRejectScriptWithoutAiGenContext() {
        String error = validate("\n" +
                "                loadToGenAi('Products', {\n" +
                "                    Name: this.Name\n" +
                "                });\n");
        assertThat(error).isNotNull();
        assertThat(error).contains("ai.genContext");
    }

    // C# GenAiTransformation.ValidateScript has no special empty-script message
    @Test
    public void shouldRejectEmptyScript() {
        assertThat(validate("")).isEqualTo("You must call the ai.genContext(ctx) function in your script");
    }

    @Test
    public void shouldAcceptScriptWithAiGenContextAsPartOfLargerText() {
        String error = validate("\n" +
                "                // First process the document\n" +
                "                var context = {\n" +
                "                    name: this.Name,\n" +
                "                    price: this.Price\n" +
                "                };\n" +
                "                \n" +
                "                // Send to AI with ai.genContext\n" +
                "                ai.genContext(context);\n");
        assertThat(error).isNull();
    }
}
