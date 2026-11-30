package com.naturalist.spring;

import org.junit.jupiter.api.Test;
import org.springframework.core.convert.ConversionException;
import org.springframework.core.convert.TypeDescriptor;
import org.springframework.core.convert.support.DefaultConversionService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A request's text reads an enum constant by its name in any case ({@code /insects/guild/pollinator}), and an unknown
 * name is null, not a conversion failure.
 */
class EnumConversionTest {

    enum Guild {
        POLLINATOR,
        PREDATOR
    }

    private static DefaultConversionService registered() {
        DefaultConversionService service = new DefaultConversionService();
        NamedValueConversion.register(service);
        return service;
    }

    @Test
    void knownName_convertsToItsConstant() {
        assertThat(registered().convert("POLLINATOR", Guild.class)).isEqualTo(Guild.POLLINATOR);
    }

    @Test
    void unknownName_isNull_notAConversionFailure() {
        assertThatThrownBy(() -> new DefaultConversionService().convert("xx-not-a-guild", Guild.class))
                .isInstanceOf(ConversionException.class);

        assertThat(registered().convert("xx-not-a-guild", Guild.class)).isNull();
    }

    @Test
    void aTargetNamingNoConcreteEnum_isNull() {
        assertThat(new EnumConversion().convert("POLLINATOR", TypeDescriptor.valueOf(String.class),
                TypeDescriptor.valueOf(Enum.class))).isNull();
    }

    @Test
    void nameInAnyCase_convertsToItsConstant() {
        assertThat(registered().convert("pollinator", Guild.class)).isEqualTo(Guild.POLLINATOR);
        assertThat(registered().convert("Predator", Guild.class)).isEqualTo(Guild.PREDATOR);
    }

    @Test
    void blankOrMissing_isNull() {
        assertThat(registered().convert("", Guild.class)).isNull();
        assertThat(new EnumConversion().convert(null, TypeDescriptor.valueOf(String.class),
                TypeDescriptor.valueOf(Guild.class))).isNull();
    }
}
