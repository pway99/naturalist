package com.naturalist.authority.eol.traits;

/**
 * One row of a text table ({@code source}, {@code citation}, {@code remark}, {@code method}, {@code subject_name},
 * {@code literal}): the id the insert generates, and the text. A write holder only; reads join the text in.
 */
final class EolTraitText {
    Integer id;                // numeric identity; null before insert.
    String text;

    static EolTraitText of(String text) {
        EolTraitText row = new EolTraitText();
        row.text = text;
        return row;
    }
}
