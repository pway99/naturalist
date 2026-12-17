package com.naturalist.identification;

import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.ValueObject;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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

    /** The rules a correction's text keeps, by the names {@link #parse} and {@link #brokenRules} count them under. */
    public static final List<String> RULES = List.of(Tokens.ONE_EOL_PAGE, Tokens.AT_MOST_TEN_LINKS,
            Tokens.LINKS_ARE_WEB_ADDRESSES);

    /**
     * The links in {@code text}. Refuses, naming the broken rule, text without exactly one EOL page
     * ({@code oneEolPage}), with more than {@link #MAX_LINKS} links ({@code atMostTenLinks}), or with a token
     * that is neither a page nor a web address ({@code linksAreWebAddresses}). An edge checks the text with
     * {@link #brokenRules} first, so this refusal is the backstop.
     */
    public static CorrectionLinks parse(String text) {
        MethodObserver methodObserver = observer.forMethod("parse");
        methodObserver.arguments(i -> i
                .notNull(text, "text"))
                .throwWhenInvalid();
        Tokens tokens = Tokens.of(text);
        Map<String, Boolean> rules = tokens.rules();
        methodObserver.state(s -> rules.forEach((rule, kept) -> s.isTrue(kept, rule)))
                .throwWhenInvalid();
        return new CorrectionLinks(EolPageId.of(tokens.pages().iterator().next()), tokens.citations());
    }

    /**
     * The rules of {@link #RULES} that {@code text} breaks, in that order; empty when {@link #parse} would accept it.
     * Never throws: a naturalist's typo is answered at the edge, not refused here. Null text is no text, which names no
     * EOL page.
     */
    public static Set<String> brokenRules(@Nullable String text) {
        Set<String> broken = new LinkedHashSet<String>();
        Tokens.of(text == null ? "" : text).rules().forEach((rule, kept) -> {
            if (!kept) {
                broken.add(rule);
            }
        });
        return Collections.unmodifiableSet(broken);
    }

    /** The text's tokens as EOL pages and other links: the one reading {@link #parse} and its check share. */
    private record Tokens(Set<String> pages, List<WebAddress> citations) {

        static final String ONE_EOL_PAGE = "oneEolPage";
        static final String AT_MOST_TEN_LINKS = "atMostTenLinks";
        static final String LINKS_ARE_WEB_ADDRESSES = "linksAreWebAddresses";

        static Tokens of(String text) {
            Set<String> pages = new LinkedHashSet<String>();
            Set<String> others = new LinkedHashSet<String>();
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
            List<WebAddress> citations = new ArrayList<WebAddress>();
            for (String other : others) {
                citations.add(WebAddress.of(other));
            }
            return new Tokens(pages, List.copyOf(citations));
        }

        /** Each rule of {@link #RULES} and whether these tokens keep it, in that order. */
        Map<String, Boolean> rules() {
            Map<String, Boolean> rules = new LinkedHashMap<String, Boolean>();
            rules.put(ONE_EOL_PAGE, pages.size() == 1 && EolPageId.of(pages.iterator().next()).isValid());
            rules.put(AT_MOST_TEN_LINKS, pages.size() + citations.size() <= MAX_LINKS);
            rules.put(LINKS_ARE_WEB_ADDRESSES, citations.stream().allMatch(WebAddress::isValid));
            return rules;
        }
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
