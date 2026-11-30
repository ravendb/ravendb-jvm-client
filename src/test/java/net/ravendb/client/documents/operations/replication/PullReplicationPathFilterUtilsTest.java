package net.ravendb.client.documents.operations.replication;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class PullReplicationPathFilterUtilsTest {

    @Test
    public void normalizeTrimsAndDropsEmptyEntries() {
        String[] result = PullReplicationPathFilterUtils.normalize(new String[]{" users/* ", "", "  ", null, "orders/"});

        assertThat(result)
                .containsExactly("users/*", "orders/");
    }

    @Test
    public void normalizeReturnsNullForNullInput() {
        assertThat(PullReplicationPathFilterUtils.normalize(null)).isNull();
    }

    @Test
    public void normalizeReturnsEmptyArrayWhenAllEntriesAreBlank() {
        assertThat(PullReplicationPathFilterUtils.normalize(new String[]{" ", "", null})).isEmpty();
    }

    @Test
    public void normalizeAndValidateAcceptsWildcardPrecededBySlashOrDash() {
        assertThat(PullReplicationPathFilterUtils.normalizeAndValidate(new String[]{"users/*", "orders-*"}, "filter"))
                .containsExactly("users/*", "orders-*");
    }

    @Test
    public void normalizeAndValidateRejectsWildcardWithInvalidPrecedingCharacter() {
        assertThatThrownBy(() -> PullReplicationPathFilterUtils.normalizeAndValidate(new String[]{"users*"}, "filter"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("the previous character must be '/' or '-'");
    }

    @Test
    public void normalizeAndValidateAcceptsSingleWildcard() {
        assertThat(PullReplicationPathFilterUtils.normalizeAndValidate(new String[]{"*"}, "filter"))
                .containsExactly("*");
    }

    // ported from Node RavenDB_16961

    @Test
    public void normalizeReturnsEmptyArrayForEmptyInput() {
        assertThat(PullReplicationPathFilterUtils.normalize(new String[0])).isEmpty();
    }

    @Test
    public void normalizeAndValidateRejectionMessageContainsTheBadPath() {
        assertThatThrownBy(() -> PullReplicationPathFilterUtils.normalizeAndValidate(new String[]{"users*"}, "filter"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("users*");
    }

    @Test
    public void normalizeAndValidateRejectsLetterBeforeWildcardAfterSlash() {
        assertThatThrownBy(() -> PullReplicationPathFilterUtils.normalizeAndValidate(new String[]{"foo/bar*"}, "filter"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("foo/bar*");
    }

    @Test
    public void normalizeAndValidateAcceptsSlashDashWildcard() {
        assertThat(PullReplicationPathFilterUtils.normalizeAndValidate(new String[]{"docs/-*"}, "filter"))
                .containsExactly("docs/-*");
    }
}
