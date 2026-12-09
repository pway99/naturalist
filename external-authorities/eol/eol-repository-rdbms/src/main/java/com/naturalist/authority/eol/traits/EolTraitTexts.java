package com.naturalist.authority.eol.traits;

import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.function.ToIntFunction;

/**
 * Writes a record's texts into the text tables, one new row per text and write: the repository write path never
 * de-duplicates (the importer does, while it stages), so two records written with the same citation hold two equal
 * rows, which reads cannot tell apart from one shared row.
 */
final class EolTraitTexts {

    private static final Observer observer = Observer.forClass(EolTraitTexts.class);

    private final EolTraitTextMapper mapper;

    EolTraitTexts(EolTraitTextMapper mapper) {
        observer.arguments("constructor", i -> i
                .notNull(mapper, "mapper"))
                .throwWhenInvalid();
        this.mapper = mapper;
    }

    /** The new {@code source} row's id; null, and nothing written, for a null text. */
    @Nullable
    Integer source(@Nullable String text) {
        return insert(text, mapper::insertSource);
    }

    @Nullable
    Integer citation(@Nullable String text) {
        return insert(text, mapper::insertCitation);
    }

    @Nullable
    Integer remark(@Nullable String text) {
        return insert(text, mapper::insertRemark);
    }

    @Nullable
    Integer method(@Nullable String text) {
        return insert(text, mapper::insertMethod);
    }

    @Nullable
    Integer subjectName(@Nullable String text) {
        return insert(text, mapper::insertSubjectName);
    }

    @Nullable
    Integer literal(@Nullable String text) {
        return insert(text, mapper::insertLiteral);
    }

    private @Nullable Integer insert(@Nullable String text, ToIntFunction<EolTraitText> insert) {
        if (text == null) return null;
        EolTraitText row = EolTraitText.of(text);
        insert.applyAsInt(row);
        // A guard on the driver's generated key: without it the record would point at no text and lose it.
        observer.state("insert", s -> s
                .notNull(row.id, "generatedId"))
                .throwWhenInvalid();
        return row.id;
    }
}
