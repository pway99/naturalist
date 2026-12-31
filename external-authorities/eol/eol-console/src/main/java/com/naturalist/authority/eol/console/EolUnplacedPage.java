package com.naturalist.authority.eol.console;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolPageTraits;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * An EOL page the imported hierarchy does not hold, as the browser shows it: its TraitBank facts and the names those
 * facts need. EOL keeps facts under such pages (the bird orders' among them), but without a taxon there is no name,
 * lineage or children to show.
 */
public record EolUnplacedPage(EolPageTraits traits, EolNames names) implements ReadModel {

    /** The page by its id: the hierarchy, which would name it, does not hold it. */
    public String title() {
        return "EOL page " + NamedValues.value(page());
    }

    /** The page the facts are on. */
    public EolPageId page() {
        return traits.page();
    }

    /** The names the page's own records give their subject, each once; a fact inherited from another page names that one. */
    public List<String> recordedAs() {
        return traits.groups().stream()
                .flatMap(group -> group.first().stream())
                .filter(entry -> entry.inheritedFrom() == null)
                .map(entry -> entry.trait().scientificName())
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .readModel(traits, "traits")
                .valueObject(names, "names");
    }
}
