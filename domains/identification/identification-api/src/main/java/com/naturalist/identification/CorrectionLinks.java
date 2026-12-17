package com.naturalist.identification;

import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.ValueObject;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a naturalist gives to correct an identification: exactly one EOL page, and the other links that
 * support it. The text is one link per line (or space-separated); the EOL page is a bare page number or an
 * {@code eol.org/pages/{n}} address, and every other token is a web address kept as a citation.
 *
 * @param page      the EOL page the identification is corrected to
 * @param citations the other links, in the order given, without the EOL page
 */
public record CorrectionLinks(EolPageId page, List<WebAddress> citations) implements ValueObject {

    /** The most links, the EOL page included, one correction may carry. */
    public static final int MAX_LINKS = 10;

    private static final Observer observer = Observer.forClass(CorrectionLinks.class);

    private static final Pattern BARE_PAGE = Pattern.compile("\\d+");
    private static final Pattern EOL_PAGE_LINK = Pattern.compile(
            "https?://(?:www\\.)?eol\\.org/pages/(\\d+)(?:[/?#].*)?", Pattern.CASE_INSENSITIVE);

    /**
     * The links in {@code text}. Refuses, naming the broken rule, text without exactly one EOL page
     * ({@code oneEolPage}), with more than {@link #MAX_LINKS} links ({@code atMostTenLinks}), or with a token
     * that is neither a page nor a web address ({@code linksAreWebAddresses}).
     */
    public static CorrectionLinks parse(String text) {
        MethodObserver methodObserver = observer.forMethod("parse");
        methodObserver.arguments(i -> i
                .notNull(text, "text"))
                .throwWhenInvalid();
        Set<String> pages = new LinkedHashSet<>();
        Set<String> others = new LinkedHashSet<>();
        for (String token : text.strip().split("\\s+")) {
            if (token.isEmpty()) {
                continue;
            }
            Matcher link = EOL_PAGE_LINK.matcher(token);
            if (BARE_PAGE.matcher(token).matches()) {
                pages.add(token);
            } else if (link.matches()) {
                pages.add(link.group(1));
            } else {
                others.add(token);
            }
        }
        List<WebAddress> citations = new ArrayList<>();
        for (String other : others) {
            citations.add(WebAddress.of(other));
        }
        boolean oneEolPage = pages.size() == 1 && EolPageId.of(pages.iterator().next()).isValid();
        boolean allWebAddresses = citations.stream().allMatch(WebAddress::isValid);
        int links = pages.size() + citations.size();
        methodObserver.state(s -> s
                .isTrue(oneEolPage, "oneEolPage")
                .isTrue(links <= MAX_LINKS, "atMostTenLinks")
                .isTrue(allWebAddresses, "linksAreWebAddresses"))
                .throwWhenInvalid();
        return new CorrectionLinks(EolPageId.of(pages.iterator().next()), List.copyOf(citations));
    }

    /** The EOL page's address, as the journal links to it. */
    public WebAddress pageLink() {
        return Eol.deepLink(page);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedValue(page, "page")
                .notNull(citations, "citations")
                .whenNotNull(citations, c -> c
                        .noNullElements(citations, "citations")
                        .atMost(citations.size(), MAX_LINKS - 1, "citations")
                        .isTrue(citations.stream().allMatch(link -> link == null || link.isValid()),
                                "linksAreWebAddresses"));
    }
}
