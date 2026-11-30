package net.ravendb.client.primitives;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class TimeValueTest {

    @Test
    public void crossUnitComparisonShouldCompareOtherValueNotSelf() {
        TimeValue twoMonths = TimeValue.ofMonths(2);
        TimeValue thirtySeconds = TimeValue.ofSeconds(30);

        assertThat(twoMonths.compareTo(thirtySeconds)).isPositive();
        assertThat(thirtySeconds.compareTo(twoMonths)).isNegative();
    }

    @Test
    public void minValueComparedToMinValueShouldBeZero() {
        assertThat(TimeValue.MIN_VALUE.compareTo(TimeValue.MIN_VALUE)).isZero();
    }

    @Test
    public void maxValueComparedToMaxValueShouldBeZero() {
        assertThat(TimeValue.MAX_VALUE.compareTo(TimeValue.MAX_VALUE)).isZero();
    }

    @Test
    public void minValueShouldBeLessThanAnyNormalValue() {
        assertThat(TimeValue.MIN_VALUE.compareTo(TimeValue.ofSeconds(1))).isNegative();
    }

    @Test
    public void maxValueShouldBeGreaterThanAnyNormalValue() {
        assertThat(TimeValue.MAX_VALUE.compareTo(TimeValue.ofSeconds(1))).isPositive();
    }
}
