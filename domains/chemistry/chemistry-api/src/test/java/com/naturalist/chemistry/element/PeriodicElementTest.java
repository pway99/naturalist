package com.naturalist.chemistry.element;

import com.naturalist.ddd.NamedValues;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PeriodicElementTest {

    @Test
    void elementNameIsAValidLowerKebabSlug() {
        for (PeriodicElement element : PeriodicElement.values()) {
            assertThat(element.elementName().isValid())
                    .as("%s.elementName() = '%s' must be a valid EntityName",
                            element.name(), NamedValues.value(element.elementName()))
                    .isTrue();
        }
    }

    @Test
    void elementNameMatchesTheCatalogSlug() {
        assertThat(NamedValues.value(PeriodicElement.Ca.elementName())).isEqualTo("calcium");
        assertThat(NamedValues.value(PeriodicElement.Zn.elementName())).isEqualTo("zinc");
        assertThat(NamedValues.value(PeriodicElement.B.elementName())).isEqualTo("boron");
    }

    @Test
    void displayNameKeepsThePrintedForm() {
        assertThat(PeriodicElement.Ca.displayName()).isEqualTo("Calcium");
        assertThat(PeriodicElement.Zn.displayName()).isEqualTo("Zinc");
    }

    @Test
    void symbolIsTheEnumConstantName() {
        assertThat(PeriodicElement.Ca.symbol()).isEqualTo("Ca");
        assertThat(PeriodicElement.Fe.symbol()).isEqualTo("Fe");
    }
}
