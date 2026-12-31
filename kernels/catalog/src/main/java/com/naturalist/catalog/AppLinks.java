package com.naturalist.catalog;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Where the app sends a reader for an entry: its own page, else the console's, else null. */
public final class AppLinks {

    private static final Observer observer = Observer.forClass(AppLinks.class);

    private final EntityRefLinker console;
    private final List<AppRefLinker> app;

    public AppLinks(EntityRefLinker console, List<AppRefLinker> app) {
        observer.arguments("constructor", i -> i
                .notNull(console, "console")
                .notNull(app, "app")
                .noNullElements(app, "app"))
                .throwWhenInvalid();
        this.console = console;
        this.app = List.copyOf(app);
    }

    /** The first page the app has for {@code ref}, else the console's; null when neither has one, or the ref is broken. */
    public @Nullable String linkFor(EntityRef ref) {
        if (observer.arguments("linkFor", i -> i.valueObject(ref, "ref")).observe(Level.WARN).isNotValid()) {
            return null;
        }
        for (AppRefLinker linker : app) {
            String link = linker.appLinkFor(ref);
            if (link != null) {
                return link;
            }
        }
        return console.linkFor(ref);
    }
}
