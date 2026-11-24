package net.ravendb.client.documents.conventions;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class SessionPatchBehaviorTest {

    @Test
    public void defaultsToJsonPatch() {
        assertThat(new DocumentConventions().getSessionPatchBehavior())
                .isEqualTo(SessionPatchBehavior.JSON_PATCH);
    }

    @Test
    public void canBeSwitchedToJavaScriptBeforeTheConventionsAreFrozen() {
        DocumentConventions conventions = new DocumentConventions();
        conventions.setSessionPatchBehavior(SessionPatchBehavior.JAVA_SCRIPT);
        assertThat(conventions.getSessionPatchBehavior())
                .isEqualTo(SessionPatchBehavior.JAVA_SCRIPT);
    }

    @Test
    public void cannotBeChangedAfterTheConventionsAreFrozen() {
        DocumentConventions conventions = new DocumentConventions();
        conventions.freeze();
        assertThatThrownBy(() -> conventions.setSessionPatchBehavior(SessionPatchBehavior.JAVA_SCRIPT))
                .isInstanceOf(IllegalStateException.class);
        assertThat(conventions.getSessionPatchBehavior())
                .isEqualTo(SessionPatchBehavior.JSON_PATCH);
    }
}
