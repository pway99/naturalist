package com.naturalist.insects;

import com.naturalist.clades.Blattodea;
import com.naturalist.clades.Clade;
import com.naturalist.clades.Hemiptera;
import com.naturalist.clades.Holometabola;
import com.naturalist.clades.Trait;
import com.naturalist.insects.lifestage.Hemimetabolous;
import com.naturalist.insects.lifestage.Holometabolous;
import com.naturalist.insects.lifestage.MetabolyTrait;
import com.naturalist.observability.Observer;

import java.util.Set;

/**
 * Insect-domain trait declarations on clade-kernel nodes. The function
 * is pure — every declaration is a literal in the {@code switch} body
 * below, reviewed in the same PR that introduces the trait.
 *
 * <p>Pass {@link #traitsFor} as the third argument to
 * {@link com.naturalist.clades.CladeTraversal#findTrait} when resolving
 * a trait from any insect-domain consumer. The {@code default -> Set.of()}
 * arm is intentional — most clade permits in the kernel carry no
 * insect-domain trait, and forcing exhaustive {@code case} entries would
 * clutter the file without changing the result.
 *
 * <p>The kernel never imports this class; only insect-domain consumers
 * do. The clades kernel stays trait-agnostic.
 */
public final class InsectClades {

    private static final Observer observer = Observer.forClass(InsectClades.class);

    private InsectClades() {
    }

    public static Set<Trait> traitsFor(Clade clade) {
        observer.arguments("traitsFor", i -> i.notNull(clade, "clade")).throwWhenInvalid();
        return switch (clade) {
            case Holometabola _ -> Set.of(new MetabolyTrait(new Holometabolous()));
            case Hemiptera _ -> Set.of(new MetabolyTrait(new Hemimetabolous()));
            case Blattodea _ -> Set.of(new MetabolyTrait(new Hemimetabolous()));
            default -> Set.of();
        };
    }
}
