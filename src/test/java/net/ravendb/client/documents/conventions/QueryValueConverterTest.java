package net.ravendb.client.documents.conventions;

import net.ravendb.client.primitives.Reference;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class QueryValueConverterTest {

    public static class Money {
    }

    public static class Euro extends Money {
    }

    private static Object convert(DocumentConventions conventions, Object value) {
        Reference<Object> converted = new Reference<>();
        assertThat(conventions.tryConvertValueToObjectForQuery("price", value, false, converted)).isTrue();
        return converted.value;
    }

    @Test
    public void keepsSubclassConverterAheadOfBaseClassConverterRegisteredLater() {
        DocumentConventions conventions = new DocumentConventions();
        conventions.registerQueryValueConverter(Euro.class, (fieldName, value, forRange, stringValue) -> {
            stringValue.value = "euro";
            return true;
        });
        conventions.registerQueryValueConverter(Money.class, (fieldName, value, forRange, stringValue) -> {
            stringValue.value = "money";
            return true;
        });

        assertThat(convert(conventions, new Euro())).isEqualTo("euro");
        assertThat(convert(conventions, new Money())).isEqualTo("money");
    }

    @Test
    public void putsSubclassConverterAheadOfBaseClassConverterRegisteredEarlier() {
        DocumentConventions conventions = new DocumentConventions();
        conventions.registerQueryValueConverter(Money.class, (fieldName, value, forRange, stringValue) -> {
            stringValue.value = "money";
            return true;
        });
        conventions.registerQueryValueConverter(Euro.class, (fieldName, value, forRange, stringValue) -> {
            stringValue.value = "euro";
            return true;
        });

        assertThat(convert(conventions, new Euro())).isEqualTo("euro");
        assertThat(convert(conventions, new Money())).isEqualTo("money");
    }
}
