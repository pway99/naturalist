package com.naturalist.clues;

import com.naturalist.authority.eol.traits.EolAttribution;
import com.naturalist.authority.eol.traits.EolResourceName;
import com.naturalist.authority.eol.traits.EolTrait;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.naturalist.observability.Rules.only;

/**
 * Whose record a clue's answer rests on, and who collected it. The source texts and references are collected from hundreds of datasets and hold
 * raw HTML and odd addresses, so only plain text comes out, and a link only to a valid web address or a DOI. Every
 * pattern reads its text once, whatever is in it.
 */
final class ClueCredits {

    private static final Observer observer = Observer.forClass(ClueCredits.class);

    /** Global Biotic Interactions, which collects interaction records from many owners and asks for its paper to be cited. */
    private static final EolResourceName GLOBI = EolResourceName.forResourceId(396);
    private static final String GLOBI_CITED = "Global Biotic Interactions (Poelen et al., 2014)";
    private static final WebAddress GLOBI_PAPER = WebAddress.of("https://doi.org/10.1016/j.ecoinf.2014.08.005");

    private static final Pattern INATURALIST_OBSERVATION =
            Pattern.compile("https?://(?:www\\.)?inaturalist\\.org/observations/(\\d{1,18})(?!\\d)");

    /**
     * A tag, closed or cut off. A "less than" is text, and so is an address alone between angle brackets; one with
     * anything after it is a tag.
     */
    private static final Pattern TAG =
            Pattern.compile("<(?!https?://[^\\s<>\"']*+>)[a-zA-Z/!?][^>]*+(?:>|\\z)");

    /** What could still open a tag once the tags are gone. A run is matched from its first bracket, so it is read once. */
    private static final Pattern TAG_OPENING =
            Pattern.compile("(?<!<)<++(?=[a-zA-Z/!?])(?!https?://[^\\s<>\"']*+>)");

    /** The anchor most references end with, whose one word says nothing without its address. */
    private static final Pattern LINK_ANCHOR = Pattern.compile("<a\\s[^<>]*+>link</a>");

    /** The address of an anchor, its first group or its second by the quotes around it. */
    private static final Pattern ANCHOR_ADDRESS = Pattern.compile(
            "<a(?=\\s)[^<>]*?\\shref=(?:'(https?://[^\\s<>\"']++)'|\"(https?://[^\\s<>\"']++)\")");

    private static final Pattern ADDRESS_OR_DOI =
            Pattern.compile("(https?://[^\\s<>\"']++)|\\b(10\\.\\d{4,9}/[^\\s<>\"']++)");

    private static final String DOI_RESOLVER = "https://doi.org/";

    /** What a source text ends with, before the address and the day it was read. */
    private static final String ACCESSED = "Accessed at";

    private ClueCredits() {
    }

    /** The credit of {@code trait}, whose {@code attribution} lists the references of its record. */
    static ClueCredit credit(EolTrait trait, EolAttribution attribution) {
        observer.arguments("credit", i -> i
                .namedEntity(trait, "trait", only(EolTrait::name))
                .readModel(attribution, "attribution", only(EolAttribution::resource, EolAttribution::resourceTitle,
                        EolAttribution::record, EolAttribution::references)))
                .throwWhenInvalid();
        for (String reference : attribution.references()) {
            Matcher observation = INATURALIST_OBSERVATION.matcher(reference);
            if (observation.find()) {
                return credit("iNaturalist observation " + observation.group(1),
                        WebAddress.of(observation.group()), attribution);
            }
        }
        return credit(original(trait.source(), attribution.resourceTitle()), link(attribution.references()), attribution);
    }

    /** Who collected the record is a fact of its dataset, whoever the original is by. */
    private static ClueCredit credit(String original, @Nullable WebAddress originalLink, EolAttribution attribution) {
        boolean globi = GLOBI.equals(attribution.resource());
        return new ClueCredit(original, originalLink,
                globi ? GLOBI_CITED : plain(attribution.resourceTitle()),
                globi ? GLOBI_PAPER : null,
                attribution.record());
    }

    /** The source text as plain text, or the dataset's title when it says nothing. */
    private static String original(@Nullable String source, String datasetTitle) {
        String text = plain(StringUtils.defaultString(source));
        int accessed = text.lastIndexOf(ACCESSED);
        String original = accessed < 0 ? text : text.substring(0, accessed).strip();
        return original.isEmpty() ? plain(datasetTitle) : original;
    }

    /**
     * The first valid address or DOI a reader of a reference sees and, when it shows none, the first its anchors lead
     * to: some references hold their address there alone. Nothing else inside a tag is an address.
     */
    private static @Nullable WebAddress link(List<String> references) {
        for (String reference : references) {
            // a tag ends an address: what follows it is not the address's
            Matcher shown = ADDRESS_OR_DOI.matcher(TAG.matcher(reference).replaceAll(" "));
            while (shown.find()) {
                WebAddress address = WebAddress.of(shown.group(1) != null
                        ? withoutPunctuation(shown.group(1))
                        : DOI_RESOLVER + withoutPunctuation(shown.group(2)));
                if (address.isValid()) return address;
            }
            Matcher anchor = ANCHOR_ADDRESS.matcher(reference);
            while (anchor.find()) {
                WebAddress address = WebAddress.of(anchor.group(1) != null ? anchor.group(1) : anchor.group(2));
                if (address.isValid()) return address;
            }
        }
        return null;
    }

    /** {@code text} without its tags, and with none made of what stood around them. */
    private static String plain(String text) {
        String withoutLinks = LINK_ANCHOR.matcher(text).replaceAll(" ");
        String withoutTags = StringUtils.normalizeSpace(TAG.matcher(withoutLinks).replaceAll(""));
        return TAG_OPENING.matcher(withoutTags).replaceAll("");
    }

    /** The sentence's own punctuation is not the address's, nor is a closing bracket the address never opened. */
    private static String withoutPunctuation(String address) {
        int round = StringUtils.countMatches(address, ')') - StringUtils.countMatches(address, '(');
        int square = StringUtils.countMatches(address, ']') - StringUtils.countMatches(address, '[');
        int end = address.length();
        while (end > 0) {
            char last = address.charAt(end - 1);
            if (last == ')' && round > 0) {
                round--;
            } else if (last == ']' && square > 0) {
                square--;
            } else if (".,;:".indexOf(last) < 0) {
                break;
            }
            end--;
        }
        return address.substring(0, end);
    }
}
