package com.naturalist.authority.eol.traits;

import com.naturalist.observability.Observer;

/**
 * One row of a text table ({@code source}, {@code citation}, {@code remark}, {@code method}, {@code subject_name},
 * {@code literal}): the id the insert generates, and the text. A write holder only; reads join the text in.
 */
final class EolTraitText {
    Integer id;                // numeric identity; null before insert.
    String text;

    private static final Observer observer = Observer.forClass(EolTraitText.class);

    static EolTraitText of(String text) {
        observer.arguments("of", i -> i
                .notNull(text, "text"))
                .throwWhenInvalid();
        EolTraitText row = new EolTraitText();
        row.text = text;
        return row;
    }
}
