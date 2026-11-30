package net.ravendb.client.documents.conventions;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class DocumentConventionsTest {

    @Test
    public void identityPartsSeparator_shouldRejectPipeCharacter() {
        DocumentConventions conventions = new DocumentConventions();

        assertThatThrownBy(() -> conventions.setIdentityPartsSeparator('|'))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Cannot set identity parts separator to '|'");
    }

    @Test
    public void identityPartsSeparator_shouldAllowChangingToValidValue() {
        DocumentConventions conventions = new DocumentConventions();
        conventions.setIdentityPartsSeparator('-');
        assertThat(conventions.getIdentityPartsSeparator()).isEqualTo('-');
    }
}
