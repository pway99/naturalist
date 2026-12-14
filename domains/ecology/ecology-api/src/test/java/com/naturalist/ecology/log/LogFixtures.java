package com.naturalist.ecology.log;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantSpeciesName;

import java.util.List;

/** Shared fixtures for the log record tests: two catalogue references in two domains, and the violation lookup. */
final class LogFixtures {

    private record Insects() implements DomainId {
        @Override
        public String value() {
            return "insects";
        }
    }

    private record Plants() implements DomainId {
        @Override
        public String value() {
            return "plants";
        }
    }

    static final EntityRef BEE = new EntityRef(new Insects(), InsectSpeciesName.of("honey-bee"));
    static final EntityRef CLOVER = new EntityRef(new Plants(), PlantSpeciesName.of("white-clover"));
    static final EntityRef WASP = new EntityRef(new Insects(), InsectSpeciesName.of("paper-wasp"));

    private LogFixtures() {
    }

    /** The names of every violation of {@code observable}, relative to the observation point. */
    static List<String> violations(Observer observer, String method, Observable observable) {
        MethodObserver methodObserver = observer.forMethod(method);
        InvariantObservation result = methodObserver.observable(observable, "subject");
        return List.copyOf(result.violationNamesRemovingPrefix(methodObserver.observationPoint()));
    }
}
