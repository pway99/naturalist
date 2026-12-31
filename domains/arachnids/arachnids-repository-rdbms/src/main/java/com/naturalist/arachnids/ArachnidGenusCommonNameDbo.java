package com.naturalist.arachnids;

import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one member of a {@link ArachnidGenus}'s {@code Set<CommonName>}. Stored reference is
 * the numeric {@code genus_id} (FK-enforced); the DBO carries the genus's {@code name} for the
 * mapper's JOIN projection (read) and nested-select (write).
 */
@DboSchema(table = "arachnid_genus_common_name", primaryKey = "genus_id,label",
        foreignKeys = @Fk(columns = "genus_id", references = "arachnid_genus(id)"),
        entity = ArachnidGenus.class)
final class ArachnidGenusCommonNameDbo implements Dbo {
    String genusName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String label;

    private static final Observer observer = Observer.forClass(ArachnidGenusCommonNameDbo.class);

    static ArachnidGenusCommonNameDbo from(ArachnidGenusName genusName, CommonName commonName) {
        observer.arguments("from", i -> i
                .entityName(genusName, "genusName")
                .namedValue(commonName, "commonName"))
                .throwWhenInvalid();
        ArachnidGenusCommonNameDbo d = new ArachnidGenusCommonNameDbo();
        d.genusName = NamedValues.value(genusName);
        d.label = NamedValues.value(commonName);
        return d;
    }

    CommonName toCommonName() {
        observer.state("toCommonName", s -> s.observable(this, "row")).observe(Level.WARN);
        return CommonName.of(label);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(genusName, "genusName")
                .notBlank(label, "label")
                .maxLength(label, CommonName.MAX_LENGTH, "label");
    }
}
