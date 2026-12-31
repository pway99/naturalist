package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.function.Consumer;

/**
 * One step of the field-guide clades row: a clade this guide has written up.
 *
 * @param label        the clade's display name
 * @param clade        its slug
 * @param betweenRungs true for a clade from the literature placed between two rungs of EOL's tree, which the row flags
 *                     as not in EOL's tree
 * @param narrower     its narrower clades, which the step's menu offers
 */
public record InsectCladeStep(String label, CladeName clade, boolean betweenRungs, List<InsectTreeStep> narrower)
        implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(label, "label")
                .entityName(clade, "clade")
                .observableCollection(narrower, "narrower");
    }
}
